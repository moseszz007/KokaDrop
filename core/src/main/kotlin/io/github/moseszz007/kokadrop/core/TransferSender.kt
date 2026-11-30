package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

internal fun SecureChannel.sendControl(transferId: String, type: String, message: String = "") {
	val control = ControlMsg(type = type, transferId = transferId, message = message)
	sendText(FrameType.CONTROL, KokaJson.encodeToString(ControlMsg.serializer(), control))
}

/**
 * Отправитель KokaDrop.
 *
 * Поток: TCP -> рукопожатие -> MANIFEST -> ожидание ACCEPT -> чанки по 512 КБ -> TRANSFER_END -> DONE.
 * Скорость достигается за счёт фиксированных буферов, TCP_NODELAY и отправки без промежуточных копий.
 */
class TransferSender(private val me: LocalIdentity) {

	suspend fun send(
		transferId: String,
		host: String,
		port: Int,
		peerName: String,
		sources: List<OutgoingSource>,
		control: TransferControl,
		onProgress: (TransferProgress) -> Unit,
		onSas: (String) -> Unit = {}
	): TransferResult = withContext(Dispatchers.IO) {
		val totalBytes = sources.sumOf { it.size }
		val tracker = ProgressTracker(transferId, peerName, TransferDirection.SEND, totalBytes, sources.size)
		onProgress(tracker.snapshot())

		var socket: Socket? = null
		try {
			val connection = Socket()
			socket = connection
			connection.connect(InetSocketAddress(host, port), 10_000)
			connection.tcpNoDelay = true
			connection.sendBufferSize = KokaConfig.SOCKET_BUFFER_SIZE

			val session = Handshake.client(connection, me)
			val channel = session.channel
			onSas(session.sas)
			KokaLog.d("send", "Сессия с ${session.peer.name}, SAS ${session.sas}")

			val manifest = Manifest(
				transferId = transferId,
				fromId = me.deviceId,
				fromName = me.deviceName,
				files = sources.map { FileEntry(it.relativePath, it.size, it.modified) },
				totalBytes = totalBytes
			)
			channel.sendText(FrameType.MANIFEST, KokaJson.encodeToString(Manifest.serializer(), manifest))

			val inbox = LinkedBlockingQueue<ControlMsg>(32)
			startControlReader(channel, connection, transferId, inbox)

			tracker.setState(TransferState.WAITING, "Ждём подтверждения приёма")
			onProgress(tracker.snapshot())

			val first = inbox.poll(KokaConfig.ACCEPT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
				?: return@withContext TransferResult.Failure("Устройство не отвечает")
			when (first.type) {
				ControlType.ACCEPT -> Unit
				ControlType.REJECT -> return@withContext TransferResult.Rejected(
					first.message.ifBlank { "Получатель отклонил передачу" }
				)
				else -> return@withContext TransferResult.Failure(
					first.message.ifBlank { "Передача не начата" }
				)
			}

			tracker.setState(TransferState.RUNNING, "")
			onProgress(tracker.snapshot())

			val buffer = ByteArray(KokaConfig.CHUNK_SIZE)
			for (index in sources.indices) {
				val source = sources[index]
				if (!awaitReady(control, inbox, tracker, onProgress)) {
					channel.sendControl(transferId, ControlType.CANCEL, "Отменено отправителем")
					return@withContext TransferResult.Canceled
				}

				var written = 0L
				source.open().use { input ->
					while (true) {
						if (!awaitReady(control, inbox, tracker, onProgress)) {
							return@withContext TransferResult.Canceled
						}
						val read = input.read(buffer)
						if (read < 0) break
						if (read == 0) continue
						channel.sendChunk(index, written, buffer, 0, read)
						written += read
						tracker.addBytes(read.toLong())
						if (tracker.shouldReport()) onProgress(tracker.snapshot())
					}
				}

				val indexBytes = ByteArray(4)
				putInt(indexBytes, 0, index)
				channel.send(FrameType.FILE_END, indexBytes)
				tracker.fileDone()
				onProgress(tracker.snapshot())
			}

			channel.send(FrameType.TRANSFER_END, ByteArray(0))
			tracker.setState(TransferState.RUNNING, "Завершаем")
			onProgress(tracker.snapshot())

			val done = inbox.poll(60_000, TimeUnit.MILLISECONDS)
			when {
				done == null -> {
					tracker.setState(TransferState.FAILED, "Получатель не подтвердил завершение")
					onProgress(tracker.snapshot())
					TransferResult.Failure("Получатель не подтвердил завершение")
				}

				done.type == ControlType.DONE -> {
					tracker.setState(TransferState.DONE, "Отправлено")
					onProgress(tracker.snapshot())
					TransferResult.Success
				}

				done.type == ControlType.CANCEL -> {
					tracker.setState(TransferState.CANCELED, "Отменено получателем")
					onProgress(tracker.snapshot())
					TransferResult.Canceled
				}

				else -> {
					val message = done.message.ifBlank { "Ошибка передачи" }
					tracker.setState(TransferState.FAILED, message)
					onProgress(tracker.snapshot())
					TransferResult.Failure(message)
				}
			}
		} catch (e: Exception) {
			val message = e.message ?: e.javaClass.simpleName
			tracker.setState(TransferState.FAILED, message)
			onProgress(tracker.snapshot())
			KokaLog.e("send", "Передача не удалась", e)
			TransferResult.Failure(message)
		} finally {
			try {
				socket?.close()
			} catch (_: Exception) {
			}
		}
	}

	/**
	 * Проверка паузы/отмены перед каждым чанком.
	 * @return false, если передачу нужно прервать.
	 */
	private fun awaitReady(
		control: TransferControl,
		inbox: LinkedBlockingQueue<ControlMsg>,
		tracker: ProgressTracker,
		onProgress: (TransferProgress) -> Unit
	): Boolean {
		if (control.canceled) return false
		if (control.paused) {
			tracker.setState(TransferState.PAUSED, "Пауза")
			onProgress(tracker.snapshot())
			while (control.paused && !control.canceled) {
				val message = inbox.poll(150, TimeUnit.MILLISECONDS)
				if (message != null && (message.type == ControlType.CANCEL || message.type == ControlType.ERROR)) {
					return false
				}
			}
			if (control.canceled) return false
			tracker.setState(TransferState.RUNNING, "")
			onProgress(tracker.snapshot())
		}
		val message = inbox.poll()
		if (message != null && (message.type == ControlType.CANCEL || message.type == ControlType.ERROR)) return false
		return !control.canceled
	}

	private fun startControlReader(
		channel: SecureChannel,
		socket: Socket,
		transferId: String,
		inbox: LinkedBlockingQueue<ControlMsg>
	) {
		val reader = Thread {
			try {
				while (!socket.isClosed) {
					val frame = channel.read()
					if (frame.type == FrameType.CONTROL) {
						inbox.offer(KokaJson.decodeFromString(ControlMsg.serializer(), frame.text()))
					}
				}
			} catch (_: Exception) {
				// соединение закрыто — это нормально
			} finally {
				inbox.offer(ControlMsg(ControlType.ERROR, transferId, "Соединение закрыто"))
			}
		}
		reader.name = "KokaDrop-send-reader"
		reader.isDaemon = true
		reader.start()
	}
}
