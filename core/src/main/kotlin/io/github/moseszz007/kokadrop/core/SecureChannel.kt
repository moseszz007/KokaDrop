package io.github.moseszz007.kokadrop.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

internal fun readFully(source: InputStream, buffer: ByteArray, offset: Int, length: Int) {
	var done = 0
	while (done < length) {
		val read = source.read(buffer, offset + done, length - done)
		if (read < 0) throw EOFException("Соединение закрыто")
		done += read
	}
}

internal fun putInt(target: ByteArray, offset: Int, value: Int) {
	target[offset] = (value ushr 24).toByte()
	target[offset + 1] = (value ushr 16).toByte()
	target[offset + 2] = (value ushr 8).toByte()
	target[offset + 3] = value.toByte()
}

internal fun getInt(source: ByteArray, offset: Int): Int =
	((source[offset].toInt() and 0xff) shl 24) or
		((source[offset + 1].toInt() and 0xff) shl 16) or
		((source[offset + 2].toInt() and 0xff) shl 8) or
		(source[offset + 3].toInt() and 0xff)

internal fun putLong(target: ByteArray, offset: Int, value: Long) {
	for (i in 0 until 8) {
		target[offset + i] = (value ushr (56 - i * 8)).toByte()
	}
}

internal fun getLong(source: ByteArray, offset: Int): Long {
	var value = 0L
	for (i in 0 until 8) {
		value = (value shl 8) or (source[offset + i].toLong() and 0xff)
	}
	return value
}

/** Незашифрованный кадр рукопожатия. */
class Frame(val type: Int, val payload: ByteArray)

/** Кадр внутри шифрованного канала. Буфер переиспользуется — данные валидны до следующего read(). */
class RawFrame(val type: Int, val buffer: ByteArray, val offset: Int, val length: Int) {
	fun payload(): ByteArray = buffer.copyOfRange(offset, offset + length)
	fun text(): String = String(buffer, offset, length, Charsets.UTF_8)
}

/**
 * Кадровый транспорт для этапа рукопожатия: [4 байта длины][1 байт типа][payload].
 * Работает без буферизации, чтобы не «съесть» лишние байты перед переходом на шифрованный канал.
 */
class RawFrames(private val input: InputStream, private val output: OutputStream) {
	private val header = ByteArray(5)

	fun write(type: Int, payload: ByteArray) {
		putInt(header, 0, payload.size + 1)
		header[4] = type.toByte()
		output.write(header)
		output.write(payload)
		output.flush()
	}

	fun read(): Frame {
		readFully(input, header, 0, 5)
		val length = getInt(header, 0)
		if (length < 1 || length > 1 shl 20) throw IOException("Некорректная длина кадра: $length")
		val payload = ByteArray(length - 1)
		readFully(input, payload, 0, payload.size)
		return Frame(header[4].toInt() and 0xff, payload)
	}
}

/**
 * Шифрованный канал передачи. Все кадры после рукопожатия идут через AES-256-GCM.
 * Буферы фиксированного размера — без аллокаций на каждый чанк.
 */
class SecureChannel(private val socket: Socket, private val cipher: SessionCipher) : Closeable {
	private val input = BufferedInputStream(socket.getInputStream(), 1 shl 18)
	private val output = BufferedOutputStream(socket.getOutputStream(), 1 shl 18)

	private val lengthBytes = ByteArray(4)
	private val plainOut = ByteArray(KokaConfig.CHUNK_SIZE + 64)
	private val cryptOut = ByteArray(KokaConfig.CHUNK_SIZE + 128)
	private val cryptIn = ByteArray(KokaConfig.CHUNK_SIZE + 128)
	private val plainIn = ByteArray(KokaConfig.CHUNK_SIZE + 64)

	@Synchronized
	fun send(type: Int, payload: ByteArray, offset: Int = 0, length: Int = payload.size - offset) {
		require(length + 1 <= plainOut.size) { "Слишком большой кадр: $length" }
		plainOut[0] = type.toByte()
		System.arraycopy(payload, offset, plainOut, 1, length)
		writeEncrypted(length + 1)
	}

	@Synchronized
	fun sendText(type: Int, text: String) = send(type, text.toByteArray(Charsets.UTF_8))

	/** Отправка чанка файла без промежуточных копий в куче. */
	@Synchronized
	fun sendChunk(fileIndex: Int, fileOffset: Long, data: ByteArray, dataOffset: Int, dataLength: Int) {
		require(dataLength + 13 <= plainOut.size) { "Слишком большой чанк: $dataLength" }
		plainOut[0] = FrameType.CHUNK.toByte()
		putInt(plainOut, 1, fileIndex)
		putLong(plainOut, 5, fileOffset)
		System.arraycopy(data, dataOffset, plainOut, 13, dataLength)
		writeEncrypted(13 + dataLength)
	}

	private fun writeEncrypted(plainLength: Int) {
		val size = cipher.encryptInto(plainOut, 0, plainLength, cryptOut)
		putInt(lengthBytes, 0, size)
		output.write(lengthBytes)
		output.write(cryptOut, 0, size)
		output.flush()
	}

	fun read(): RawFrame {
		readFully(input, lengthBytes, 0, 4)
		val size = getInt(lengthBytes, 0)
		if (size < 1 || size > cryptIn.size) throw IOException("Некорректный кадр: $size")
		readFully(input, cryptIn, 0, size)
		val plainSize = cipher.decryptInto(cryptIn, 0, size, plainIn)
		if (plainSize < 1) throw IOException("Пустой кадр")
		return RawFrame(plainIn[0].toInt() and 0xff, plainIn, 1, plainSize - 1)
	}

	fun setTimeout(millis: Int) {
		socket.soTimeout = millis
	}

	override fun close() {
		try {
			socket.close()
		} catch (_: IOException) {
		}
	}
}

/** Результат рукопожатия: кто собеседник, код сверки и готовый шифрованный канал. */
data class PeerSession(
	val peer: PeerInfo,
	val channel: SecureChannel,
	val sas: String
)

/**
 * Двустороннее рукопожатие KokaDrop.
 *
 * client: HELLO -> HELLO_ACK -> CONFIRM
 * server: HELLO -> HELLO_ACK -> CONFIRM
 *
 * Подписи привязаны к nonce и ephemeral-ключам обеих сторон, поэтому подмена
 * ключей по пути (MITM) ломает проверку. Долговременные ключи запоминаются (TOFU).
 */
object Handshake {

	fun client(socket: Socket, me: LocalIdentity): PeerSession {
		socket.tcpNoDelay = true
		socket.soTimeout = KokaConfig.HANDSHAKE_TIMEOUT_MS
		val raw = RawFrames(socket.getInputStream(), socket.getOutputStream())

		val eph = KokaCrypto.newKeyPair()
		val ephB64 = KokaCrypto.encodePublic(eph.public)
		val nonce = KokaCrypto.b64(KokaCrypto.randomBytes(32))

		val hello = PeerHello(
			id = me.deviceId,
			name = me.deviceName,
			platform = me.platform,
			identity = me.publicKeyBase64,
			eph = ephB64,
			nonce = nonce,
			sig = me.signB64(sigData("client", ephB64, nonce))
		)
		raw.write(FrameType.HELLO, KokaJson.encodeToString(PeerHello.serializer(), hello).toByteArray(Charsets.UTF_8))

		val ackFrame = raw.read()
		if (ackFrame.type != FrameType.HELLO_ACK) throw IOException("Ожидался HELLO_ACK, получено ${ackFrame.type}")
		val ack = KokaJson.decodeFromString(PeerHello.serializer(), String(ackFrame.payload, Charsets.UTF_8))

		val serverKey = KokaCrypto.decodePublic(ack.identity)
		val serverFp = KokaCrypto.fingerprint(serverKey)
		val serverSigned = sigData("server", ack.eph, ack.nonce, ephB64, nonce)
		if (!KokaCrypto.verify(serverKey, serverSigned.toByteArray(Charsets.UTF_8), KokaCrypto.unb64(ack.sig))) {
			throw SecurityException("Подпись собеседника неверна")
		}

		val confirm = PeerConfirm(me.signB64(sigData("client-confirm", ephB64, nonce, ack.eph, ack.nonce)))
		raw.write(
			FrameType.CONFIRM,
			KokaJson.encodeToString(PeerConfirm.serializer(), confirm).toByteArray(Charsets.UTF_8)
		)

		val shared = KokaCrypto.ecdh(eph.private, KokaCrypto.decodePublic(ack.eph))
		val key = deriveKey(shared, nonce, ack.nonce, me.fingerprint, serverFp)
		val sas = KokaCrypto.sas(key, "${me.fingerprint}|$serverFp")

		socket.soTimeout = 0
		val peer = PeerInfo(
			id = ack.id,
			name = ack.name,
			platform = ack.platform,
			fingerprint = serverFp,
			publicKey = ack.identity
		)
		return PeerSession(peer, SecureChannel(socket, SessionCipher(key, isClient = true)), sas)
	}

	fun server(socket: Socket, me: LocalIdentity): PeerSession {
		socket.tcpNoDelay = true
		socket.soTimeout = KokaConfig.HANDSHAKE_TIMEOUT_MS
		val raw = RawFrames(socket.getInputStream(), socket.getOutputStream())

		val helloFrame = raw.read()
		if (helloFrame.type != FrameType.HELLO) throw IOException("Ожидался HELLO, получено ${helloFrame.type}")
		val hello = KokaJson.decodeFromString(PeerHello.serializer(), String(helloFrame.payload, Charsets.UTF_8))

		val clientKey = KokaCrypto.decodePublic(hello.identity)
		val clientFp = KokaCrypto.fingerprint(clientKey)
		if (!KokaCrypto.verify(clientKey, sigData("client", hello.eph, hello.nonce).toByteArray(Charsets.UTF_8), KokaCrypto.unb64(hello.sig))) {
			throw SecurityException("Подпись клиента неверна")
		}

		val eph = KokaCrypto.newKeyPair()
		val ephB64 = KokaCrypto.encodePublic(eph.public)
		val nonce = KokaCrypto.b64(KokaCrypto.randomBytes(32))
		val ack = PeerHello(
			id = me.deviceId,
			name = me.deviceName,
			platform = me.platform,
			identity = me.publicKeyBase64,
			eph = ephB64,
			nonce = nonce,
			sig = me.signB64(sigData("server", ephB64, nonce, hello.eph, hello.nonce))
		)
		raw.write(FrameType.HELLO_ACK, KokaJson.encodeToString(PeerHello.serializer(), ack).toByteArray(Charsets.UTF_8))

		val confirmFrame = raw.read()
		if (confirmFrame.type != FrameType.CONFIRM) throw IOException("Ожидался CONFIRM, получено ${confirmFrame.type}")
		val confirm = KokaJson.decodeFromString(PeerConfirm.serializer(), String(confirmFrame.payload, Charsets.UTF_8))
		val confirmSigned = sigData("client-confirm", hello.eph, hello.nonce, ephB64, nonce)
		if (!KokaCrypto.verify(clientKey, confirmSigned.toByteArray(Charsets.UTF_8), KokaCrypto.unb64(confirm.sig))) {
			throw SecurityException("Клиент не подтвердил сессию")
		}

		val shared = KokaCrypto.ecdh(eph.private, KokaCrypto.decodePublic(hello.eph))
		val key = deriveKey(shared, hello.nonce, nonce, clientFp, me.fingerprint)
		val sas = KokaCrypto.sas(key, "$clientFp|${me.fingerprint}")

		socket.soTimeout = 0
		val peer = PeerInfo(
			id = hello.id,
			name = hello.name,
			platform = hello.platform,
			fingerprint = clientFp,
			publicKey = hello.identity
		)
		return PeerSession(peer, SecureChannel(socket, SessionCipher(key, isClient = false)), sas)
	}

	private fun sigData(
		role: String,
		eph: String,
		nonce: String,
		peerEph: String = "",
		peerNonce: String = ""
	): String = "KokaDrop|${KokaConfig.PROTOCOL_VERSION}|$role|$eph|$nonce|$peerEph|$peerNonce"

	private fun deriveKey(
		shared: ByteArray,
		clientNonce: String,
		serverNonce: String,
		clientFp: String,
		serverFp: String
	): ByteArray {
		val salt = KokaCrypto.unb64(clientNonce) + KokaCrypto.unb64(serverNonce)
		val info = "KokaDrop/v1/session|$clientFp|$serverFp".toByteArray(Charsets.UTF_8)
		return KokaCrypto.hkdf(shared, salt, info, 32)
	}
}
