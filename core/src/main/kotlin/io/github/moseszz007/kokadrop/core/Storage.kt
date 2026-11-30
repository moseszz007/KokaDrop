package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.io.File
import java.security.KeyPair
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Пользовательские настройки KokaDrop. */
@Serializable
data class AppSettings(
	val deviceName: String = "",
	val autoAcceptTrusted: Boolean = true,
	val saveDir: String = "",
	val defaultPeerId: String = "",
	val startHidden: Boolean = true,
	val showPuck: Boolean = true,
	val startOnBoot: Boolean = true
)

@Serializable
data class TrustedPeer(
	val fingerprint: String,
	val name: String = "",
	val platform: String = "",
	val addedAt: Long = 0L
)

@Serializable
private data class StoredIdentity(
	val deviceId: String = "",
	val privateKey: String = "",
	val publicKey: String = ""
)

@Serializable
private data class TrustedList(val peers: List<TrustedPeer> = emptyList())

/**
 * Хранилище идентичности устройства (пара ключей + deviceId).
 * Лежит в приватной папке приложения: `%LOCALAPPDATA%\KokaDrop` или files dir Android.
 */
class IdentityStore(private val file: File) {

	fun loadOrCreate(defaultName: String, platform: String): LocalIdentity {
		val stored = read()
		if (stored != null && stored.privateKey.isNotBlank() && stored.publicKey.isNotBlank()) {
			try {
				val pair = KeyPair(
					KokaCrypto.decodePublic(stored.publicKey),
					KokaCrypto.decodePrivate(stored.privateKey)
				)
				val id = stored.deviceId.ifBlank { UUID.randomUUID().toString() }
				return LocalIdentity(id, defaultName, platform, pair)
			} catch (e: Exception) {
				KokaLog.e("identity", "Повреждён ключ устройства, создаём новый", e)
			}
		}
		val pair = KokaCrypto.newKeyPair()
		val identity = LocalIdentity(UUID.randomUUID().toString(), defaultName, platform, pair)
		write(
			StoredIdentity(
				deviceId = identity.deviceId,
				privateKey = KokaCrypto.encodePrivate(pair.private),
				publicKey = identity.publicKeyBase64
			)
		)
		return identity
	}

	private fun read(): StoredIdentity? = try {
		if (!file.exists()) null else KokaJson.decodeFromString(StoredIdentity.serializer(), file.readText())
	} catch (_: Exception) {
		null
	}

	private fun write(value: StoredIdentity) {
		try {
			file.parentFile?.mkdirs()
			file.writeText(KokaJson.encodeToString(StoredIdentity.serializer(), value))
		} catch (e: Exception) {
			KokaLog.e("identity", "Не удалось сохранить идентичность", e)
		}
	}
}

/** JSON-хранилище настроек с реактивным потоком для UI. */
class SettingsStore(private val file: File) {
	private val _settings = MutableStateFlow(read())
	val settings: StateFlow<AppSettings> = _settings

	fun update(transform: (AppSettings) -> AppSettings): AppSettings {
		val next = transform(_settings.value)
		_settings.value = next
		save(next)
		return next
	}

	private fun read(): AppSettings = try {
		if (!file.exists()) AppSettings() else KokaJson.decodeFromString(AppSettings.serializer(), file.readText())
	} catch (_: Exception) {
		AppSettings()
	}

	private fun save(value: AppSettings) {
		try {
			file.parentFile?.mkdirs()
			file.writeText(KokaJson.encodeToString(AppSettings.serializer(), value))
		} catch (e: Exception) {
			KokaLog.e("settings", "Не удалось сохранить настройки", e)
		}
	}
}

/** Список доверенных устройств (TOFU-пиннинг по отпечатку ключа). */
class TrustStore(private val file: File) {
	private val peers = ConcurrentHashMap<String, TrustedPeer>()

	init {
		load()
	}

	fun isTrusted(fingerprint: String): Boolean = peers.containsKey(fingerprint)

	fun list(): List<TrustedPeer> = peers.values.sortedBy { it.name.lowercase() }

	fun add(peer: PeerInfo) {
		peers[peer.fingerprint] = TrustedPeer(
			fingerprint = peer.fingerprint,
			name = peer.name,
			platform = peer.platform,
			addedAt = System.currentTimeMillis()
		)
		save()
	}

	fun remove(fingerprint: String) {
		peers.remove(fingerprint)
		save()
	}

	private fun load() {
		try {
			if (!file.exists()) return
			val list = KokaJson.decodeFromString(TrustedList.serializer(), file.readText())
			for (peer in list.peers) peers[peer.fingerprint] = peer
		} catch (e: Exception) {
			KokaLog.e("trust", "Не удалось прочитать список доверия", e)
		}
	}

	private fun save() {
		try {
			file.parentFile?.mkdirs()
			file.writeText(KokaJson.encodeToString(TrustedList.serializer(), TrustedList(peers.values.toList())))
		} catch (e: Exception) {
			KokaLog.e("trust", "Не удалось сохранить список доверия", e)
		}
	}
}
