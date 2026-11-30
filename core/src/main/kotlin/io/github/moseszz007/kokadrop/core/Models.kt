package io.github.moseszz007.kokadrop.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Общий JSON-кодек протокола. */
val KokaJson: Json = Json {
	ignoreUnknownKeys = true
	isLenient = true
	encodeDefaults = true
}

/**
 * UDP-анонс устройства. Рассылается каждые 3 секунды в мультикаст-группу.
 * `port` — фактический порт TCP-сервера приёма, может отличаться от базового.
 */
@Serializable
data class Announce(
	val v: Int = KokaConfig.PROTOCOL_VERSION,
	val kind: String = "announce",
	val id: String,
	val name: String,
	val platform: String,
	val port: Int,
	val fp: String
)

/** Приветствие рукопожатия (используется в обе стороны: HELLO и HELLO_ACK). */
@Serializable
data class PeerHello(
	val v: Int = KokaConfig.PROTOCOL_VERSION,
	val id: String = "",
	val name: String = "",
	val platform: String = "",
	/** Долговременный публичный ключ устройства, base64 (X.509 SPKI). */
	val identity: String = "",
	/** Одноразовый (ephemeral) публичный ключ сессии, base64. */
	val eph: String = "",
	val nonce: String = "",
	val sig: String = ""
)

/** Подтверждение клиента: подпись обеих сторон рукопожатия. */
@Serializable
data class PeerConfirm(val sig: String = "")

/** Один файл в манифесте передачи. Путь всегда относительный, с '/' внутри. */
@Serializable
data class FileEntry(
	val path: String,
	val size: Long,
	val modified: Long = 0L
)

/** Манифест передачи: список файлов и суммарный объём. */
@Serializable
data class Manifest(
	val transferId: String,
	val fromId: String = "",
	val fromName: String = "",
	val files: List<FileEntry>,
	val totalBytes: Long
)

/** Управляющее сообщение внутри зашифрованного канала. */
@Serializable
data class ControlMsg(
	val type: String,
	val transferId: String = "",
	val message: String = "",
	val bytes: Long = 0L,
	val filesDone: Int = 0,
	val filesTotal: Int = 0
)

object ControlType {
	const val ACCEPT = "accept"
	const val REJECT = "reject"
	const val PAUSE = "pause"
	const val RESUME = "resume"
	const val CANCEL = "cancel"
	const val PROGRESS = "progress"
	const val DONE = "done"
	const val ERROR = "error"
}

/** Кадры протокола. */
object FrameType {
	const val HELLO = 1
	const val HELLO_ACK = 2
	const val CONFIRM = 3

	const val MANIFEST = 10
	const val CHUNK = 11
	const val FILE_END = 12
	const val TRANSFER_END = 13

	const val CONTROL = 20
}

/** Описание собеседника, полученное после рукопожатия. */
data class PeerInfo(
	val id: String,
	val name: String,
	val platform: String,
	val fingerprint: String,
	val publicKey: String
)

/** Направление и состояние передачи для UI. */
enum class TransferDirection { SEND, RECEIVE }

enum class TransferState { PREPARING, WAITING, RUNNING, PAUSED, DONE, CANCELED, FAILED }

/** Снимок прогресса передачи: используется UI обеих платформ. */
data class TransferProgress(
	val id: String,
	val peerName: String,
	val direction: TransferDirection,
	val state: TransferState,
	val bytesDone: Long = 0L,
	val bytesTotal: Long = 0L,
	val filesDone: Int = 0,
	val filesTotal: Int = 0,
	val speedBps: Long = 0L,
	val etaSeconds: Long = -1L,
	val message: String = "",
	val location: String = "",
	val startedAt: Long = System.currentTimeMillis()
) {
	val fraction: Float
		get() = if (bytesTotal <= 0L) 0f else (bytesDone.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f)
}

/** Итог отправки/приёма. */
sealed class TransferResult {
	data object Success : TransferResult()
	data class Failure(val message: String) : TransferResult()
	data object Canceled : TransferResult()
	data class Rejected(val message: String) : TransferResult()
}

/** Простое логирование: на Windows — консоль, на Android — logcat (System.out). */
object KokaLog {
	@Volatile
	var enabled: Boolean = true

	fun d(tag: String, message: String) {
		if (enabled) println("[KokaDrop/$tag] $message")
	}

	fun e(tag: String, message: String, error: Throwable? = null) {
		if (!enabled) return
		println("[KokaDrop/$tag] ERROR $message${error?.let { ": ${it.message}" } ?: ""}")
		if (error != null) error.printStackTrace()
	}
}
