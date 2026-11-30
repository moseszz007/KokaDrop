package io.github.moseszz007.kokadrop.core

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Криптография KokaDrop на стандартных средствах JDK (одинаково работает на JVM и Android).
 *
 * Схема:
 *  1. У каждого устройства есть долговременная пара ключей EC P-256 (идентичность, TOFU-пиннинг).
 *  2. Для каждой передачи стороны генерируют одноразовые (ephemeral) ключи EC P-256.
 *  3. ECDH(ephemeral) + HKDF-SHA256 -> 32-байтовый ключ AES-256-GCM.
 *  4. Идентичности подписывают эфемерные ключи и nonce (ECDSA P-256), что защищает от MITM.
 *  5. Короткий код SAS (6 цифр) можно сверить глазами при первом соединении.
 */
object KokaCrypto {
	private const val CURVE = "secp256r1"
	private const val SIGN_ALG = "SHA256withECDSA"
	private val random = SecureRandom()
	private const val HEX = "0123456789abcdef"

	fun randomBytes(size: Int): ByteArray {
		val bytes = ByteArray(size)
		random.nextBytes(bytes)
		return bytes
	}

	fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

	fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)

	fun hex(bytes: ByteArray): String {
		val chars = CharArray(bytes.size * 2)
		var i = 0
		for (b in bytes) {
			val v = b.toInt() and 0xff
			chars[i++] = HEX[v ushr 4]
			chars[i++] = HEX[v and 0x0f]
		}
		return String(chars)
	}

	fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

	fun newKeyPair(): KeyPair {
		val generator = KeyPairGenerator.getInstance("EC")
		generator.initialize(ECGenParameterSpec(CURVE), random)
		return generator.generateKeyPair()
	}

	fun encodePublic(key: PublicKey): String = b64(key.encoded)

	fun decodePublic(text: String): PublicKey =
		KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(text)))

	fun encodePrivate(key: PrivateKey): String = b64(key.encoded)

	fun decodePrivate(text: String): PrivateKey =
		KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(unb64(text)))

	/** Отпечаток устройства: 16 hex-символов от SHA-256 публичного ключа. */
	fun fingerprint(key: PublicKey): String = hex(sha256(key.encoded)).substring(0, 16)

	fun sign(privateKey: PrivateKey, data: ByteArray): ByteArray {
		val signature = Signature.getInstance(SIGN_ALG)
		signature.initSign(privateKey)
		signature.update(data)
		return signature.sign()
	}

	fun verify(publicKey: PublicKey, data: ByteArray, signature: ByteArray): Boolean = try {
		val verifier = Signature.getInstance(SIGN_ALG)
		verifier.initVerify(publicKey)
		verifier.update(data)
		verifier.verify(signature)
	} catch (e: Exception) {
		false
	}

	fun ecdh(privateKey: PrivateKey, peerPublic: PublicKey): ByteArray {
		val agreement = KeyAgreement.getInstance("ECDH")
		agreement.init(privateKey)
		agreement.doPhase(peerPublic, true)
		return agreement.generateSecret()
	}

	/** HKDF-SHA256 (RFC 5869). */
	fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
		val mac = Mac.getInstance("HmacSHA256")
		val saltKey = if (salt.isEmpty()) ByteArray(32) else salt
		mac.init(SecretKeySpec(saltKey, "HmacSHA256"))
		if (length <= 0) return ByteArray(0)
		val prk = mac.doFinal(ikm)
		mac.init(SecretKeySpec(prk, "HmacSHA256"))

		val output = ByteArray(length)
		var block = ByteArray(0)
		var offset = 0
		var counter = 1
		while (offset < length) {
			mac.update(block)
			mac.update(info)
			mac.update(counter.toByte())
			block = mac.doFinal()
			val take = minOf(block.size, length - offset)
			System.arraycopy(block, 0, output, offset, take)
			offset += take
			counter++
		}
		return output
	}

	/** Короткий код сверки (6 цифр), одинаковый на обеих сторонах. */
	fun sas(sessionKey: ByteArray, binding: String): String {
		val material = hkdf(sessionKey, "KokaDrop/sas".toByteArray(Charsets.UTF_8), binding.toByteArray(Charsets.UTF_8), 4)
		var value = 0L
		for (b in material) {
			value = (value shl 8) or (b.toLong() and 0xff)
		}
		val code = (value and 0x7fffffff) % 1_000_000
		return code.toString().padStart(6, '0')
	}
}

/**
 * Поточный шифр канала: AES-256-GCM с 96-битным nonce.
 * Nonce = 4 байта направления + 8 байт счётчика кадра.
 * Направления независимы: исходящие кадры идут с префиксом своей роли,
 * входящие — с префиксом собеседника, поэтому счётчики не пересекаются.
 */
class SessionCipher(key: ByteArray, isClient: Boolean) {
	private val secret = SecretKeySpec(key, "AES")
	private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
	private val outNonce = ByteArray(12)
	private val inNonce = ByteArray(12)
	private var outCounter = 0L
	private var inCounter = 0L

	init {
		val own = if (isClient) 0x01 else 0x02
		val peer = if (isClient) 0x02 else 0x01
		for (nonce in arrayOf(outNonce, inNonce)) {
			nonce[1] = 0x4B // 'K'
			nonce[2] = 0x44 // 'D'
			nonce[3] = 0x01
		}
		outNonce[0] = own.toByte()
		inNonce[0] = peer.toByte()
	}

	@Synchronized
	fun encryptInto(input: ByteArray, offset: Int, length: Int, output: ByteArray): Int {
		writeCounter(outNonce, outCounter)
		cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, outNonce))
		outCounter++
		return cipher.doFinal(input, offset, length, output)
	}

	@Synchronized
	fun decryptInto(input: ByteArray, offset: Int, length: Int, output: ByteArray): Int {
		writeCounter(inNonce, inCounter)
		cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, inNonce))
		inCounter++
		return cipher.doFinal(input, offset, length, output)
	}

	private fun writeCounter(nonce: ByteArray, counter: Long) {
		var value = counter
		for (i in 11 downTo 4) {
			nonce[i] = (value and 0xff).toByte()
			value = value ushr 8
		}
	}
}

/** Долговременная идентичность устройства. */
class LocalIdentity(
	val deviceId: String,
	var deviceName: String,
	val platform: String,
	val keyPair: KeyPair
) {
	val publicKeyBase64: String get() = KokaCrypto.encodePublic(keyPair.public)
	val fingerprint: String get() = KokaCrypto.fingerprint(keyPair.public)

	fun signB64(data: String): String = KokaCrypto.b64(KokaCrypto.sign(keyPair.private, data.toByteArray(Charsets.UTF_8)))
}
