package io.github.moseszz007.kokadrop.core

/**
 * Единые константы KokaDrop: порты, тайминги, размеры буферов.
 * Любое изменение сетевых констант сразу отражается на обеих платформах.
 */
object KokaConfig {
	const val APP_NAME = "KokaDrop"
	const val PROTOCOL_VERSION = 1
	const val APP_VERSION = "1.0.0"

	/** Мультикаст-группа для поиска устройств в локальной сети. */
	const val DISCOVERY_GROUP = "239.255.42.99"
	const val DISCOVERY_PORT = 47821

	/** Базовый TCP-порт передачи. Если занят — берётся следующий свободный. */
	const val TRANSFER_PORT = 47822
	const val TRANSFER_PORT_RANGE = 16

	const val ANNOUNCE_INTERVAL_MS = 3_000L
	const val PEER_TTL_MS = 11_000L

	/** Размер чанка: 512 КБ — компромисс между скоростью и расходом RAM. */
	const val CHUNK_SIZE = 512 * 1024
	const val SOCKET_BUFFER_SIZE = 1 shl 20
	const val HANDSHAKE_TIMEOUT_MS = 15_000
	const val ACCEPT_TIMEOUT_MS = 60_000

	const val PLATFORM_WINDOWS = "windows"
	const val PLATFORM_ANDROID = "android"
}
