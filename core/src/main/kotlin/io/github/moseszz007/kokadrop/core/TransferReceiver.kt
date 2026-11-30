package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/** Активная входящая передача: позволяет поставить на паузу или прервать её из UI. */
class ReceivingHandle(
	val transferId: String,
	private val socket: Socket,
	private val channel: SecureChannel
) {
	fun cancel() {
		try {
			socket.close()
		} catch (_: Exception) {
		}
	}

	fun pause() {
		try {
			channel.sendControl(transferId, ControlType.PAUSE)
		} catch (_: Exception) {
		}
	}

	fun resume() {
		try {
			channel.sendControl(transferId, ControlType.RESUME)
		} catch (_: Exception) {
		}
	}
}

/**
 * TCP-сервер приёма. Слушает один порт (со смещением, если базовый занят),
 * каждое соединение обрабатывает в отдельной корутине.
 */
class TransferServer(
	private val me: LocalIdentity,
	private val sinkFactory: () -> IncomingSink,
	private val isTrusted: (String) -> Boolean,
	private val onIncoming: (IncomingRequest) -> Unit,
	private val onProgress: (TransferProgress) -> Unit,
	private val onTrust: (PeerInfo) -> Unit
) {
	private var serverSocket: ServerSocket? = null
	private var acceptJob: Job? = null
	private val active = ConcurrentHashMap<String, ReceivingHandle>()

	@Volatile
	var port: Int = 0
		private set

	fun start(scope: CoroutineScope): Int {
		var created: ServerSocket? = null
		var selected = 0
		val first = KokaConfig.TRANSFER_PORT
		for (candidate in first until first + KokaConfig.TRANSFER_PORT_RANGE) {
			try {
				val socket = ServerSocket()
				socket.reuseAddress = true
				socket.bind(InetSocketAddress(candidate), 8)
				created = socket
				selected = candidate
				break
			} catch (_: Exception) {
				// порт занят — пробуем следующий
			}
		}
		val server = created ?: run {
			KokaLog.e("server", "Не удалось занять TCP-порт приёма")
			return 0
		}
		serverSocket = server
		port = selected
		acceptJob = scope.launch(Dispatchers.IO) {
			while (isActive) {
				val client = try {
					server.accept()
				} catch (e: Exception) {
					if (!isActive) break else continue
				}
				launch(Dispatchers.IO) { handle(client) }
			}
		}
		KokaLog.d("server", "Приём файлов на порту $selected")
		return selected
	}

	fun stop() {
		acceptJob?.cancel()
		acceptJob = null
		try {
			serverSocket?.close()
		} catch (_: Exception) {
		}
		serverSocket = null
		for (handle in active.values) handle.cancel()
		active.clear()
	}

	fun cancel(transferId: String) {
		active[transferId]?.cancel()
	}

	fun pause(transferId: String) {
		active[transferId]?.pause()
	}

	fun resume(transferId: String) {
		active[transferId]?.resume()
	}

	private suspend fun handle(socket: Socket) {
		var transferId = ""
		var channel: SecureChannel? = null
		var tracker: ProgressTracker? = null
		var openHandle: SinkHandle? = null
		var target: IncomingSink? = null

		try {
			socket.tcpNoDelay = true
			socket.receiveBufferSize = KokaConfig.SOCKET_BUFFER_SIZE

			val session = Handshake.server(socket, me)
			val secure = session.channel
			channel = secure

			val firstFrame = secure.read()
			if (firstFrame.type != FrameType.MANIFEST) {
				KokaLog.e("receive", "Ожидался MANIFEST, получено ${firstFrame.type}")
				return
			}
			val manifest = KokaJson.decodeFromString(Manifest.serializer(), firstFrame.text())
			transferId = manifest.transferId

			val entries = manifest.files.mapNotNull { entry ->
				val safe = FileManifest.sanitize(entry.path) ?: return@mapNotNull null
				FileEntry(safe, entry.size, entry.modified)
			}
			if (entries.isEmpty()) {
				secure.sendControl(transferId, ControlType.REJECT, "Нет файлов для приёма")
				return
			}

			val sink = sinkFactory()
			target = sink
			val totalBytes = entries.sumOf { it.size }
			if (sink.freeBytes() < totalBytes + 1024 * 1024) {
				secure.sendControl(transferId, ControlType.REJECT, "На устройстве мало свободного места")
				return
			}

			val progress = ProgressTracker(
				id = transferId,
				peerName = session.peer.name,
				direction = TransferDirection.RECEIVE,
				totalBytes = totalBytes,
				filesTotal = entries.size,
				location = sink.locationLabel
			)
			tracker = progress
			onProgress(progress.snapshot())

			val trusted = isTrusted(session.peer.fingerprint)
			if (!trusted) {
				progress.setState(TransferState.WAITING, "Ожидание подтверждения")
				onProgress(progress.snapshot())
				val request = IncomingRequest(
					id = transferId,
					peer = session.peer,
					manifest = manifest,
					trusted = false,
					sas = session.sas,
					locationLabel = sink.locationLabel
				)
				onIncoming(request)
				val accepted = withTimeoutOrNull(KokaConfig.ACCEPT_TIMEOUT_MS.toLong()) {
					request.awaitDecision()
				} ?: false
				if (!accepted) {
					progress.setState(TransferState.CANCELED, "Отклонено")
					onProgress(progress.snapshot())
					secure.sendControl(transferId, ControlType.REJECT, "Получатель отклонил передачу")
					return
				}
				onTrust(session.peer)
			}

			active[transferId] = ReceivingHandle(transferId, socket, secure)
			secure.sendControl(transferId, ControlType.ACCEPT)
			progress.setState(TransferState.RUNNING, "")
			onProgress(progress.snapshot())

			var currentIndex = -1
			var currentWritten = 0L

			fun closeCurrent() {
				val handle = openHandle ?: return
				sink.complete(handle)
				openHandle = null
				currentIndex = -1
				currentWritten = 0L
				progress.fileDone()
			}

			loop@ while (true) {
				val frame = secure.read()
				when (frame.type) {
					FrameType.CHUNK -> {
						val index = getInt(frame.buffer, frame.offset)
						val offset = getLong(frame.buffer, frame.offset + 4)
						val dataLength = frame.length - 12
						if (dataLength < 0) throw IOException("Повреждён чанк")

						if (index != currentIndex) {
							closeCurrent()
							val entry = entries.getOrNull(index) ?: throw IOException("Неизвестный файл #$index")
							currentIndex = index
							openHandle = sink.create(entry.path, entry.size)
						}
						if (offset != currentWritten) throw IOException("Нарушен порядок чанков")
						openHandle!!.stream.write(frame.buffer, frame.offset + 12, dataLength)
						currentWritten += dataLength
						progress.addBytes(dataLength.toLong())
						if (progress.shouldReport()) onProgress(progress.snapshot())
					}

					FrameType.FILE_END -> {
						val index = getInt(frame.buffer, frame.offset)
						if (index == currentIndex) {
							closeCurrent()
						} else {
							// пустой файл: чанков не было
							val entry = entries.getOrNull(index)
							if (entry != null) {
								val empty = sink.create(entry.path, 0)
								sink.complete(empty)
								progress.fileDone()
							}
						}
						onProgress(progress.snapshot())
					}

					FrameType.TRANSFER_END -> break@loop

					FrameType.CONTROL -> {
						val message = KokaJson.decodeFromString(ControlMsg.serializer(), frame.text())
						if (message.type == ControlType.CANCEL) throw IOException("Отменено отправителем")
					}

					else -> Unit
				}
			}

			closeCurrent()
			progress.setState(TransferState.DONE, "Сохранено в ${sink.locationLabel}")
			onProgress(progress.snapshot())
			secure.sendControl(transferId, ControlType.DONE)
			KokaLog.d("receive", "Передача $transferId завершена")
		} catch (e: Exception) {
			KokaLog.e("receive", "Приём прерван: ${e.message}", e)
			val handle = openHandle
			if (handle != null) target?.discard(handle)
			val progress = tracker
			if (progress != null && progress.currentState() != TransferState.DONE) {
				progress.setState(
					if (progress.currentState() == TransferState.CANCELED) TransferState.CANCELED else TransferState.FAILED,
					e.message ?: "Ошибка приёма"
				)
				onProgress(progress.snapshot())
			}
			try {
				channel?.sendControl(transferId, ControlType.ERROR, e.message ?: "Ошибка приёма")
			} catch (_: Exception) {
			}
		} finally {
			if (transferId.isNotEmpty()) active.remove(transferId)
			try {
				socket.close()
			} catch (_: Exception) {
			}
		}
	}
}
