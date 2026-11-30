package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** События для уведомлений (трей Windows, шторка Android). */
sealed class DeviceEvent {
	data class Completed(val progress: TransferProgress) : DeviceEvent()
	data class Failed(val message: String) : DeviceEvent()
	data class PeerTrusted(val name: String) : DeviceEvent()
	data class Incoming(val request: IncomingRequest) : DeviceEvent()
}

/**
 * Фасад KokaDrop: объединяет поиск устройств, сервер приёма и отправку.
 * Одна и та же логика используется на Windows и Android, платформенные
 * приложения только рисуют UI и подключают системные интеграции.
 */
class KokaDevice(
	val identity: LocalIdentity,
	private val settingsStore: SettingsStore,
	val trustStore: TrustStore,
	private val sinkFactory: () -> IncomingSink,
	private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
	val settings: StateFlow<AppSettings> = settingsStore.settings

	private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
	val peers: StateFlow<List<DiscoveredPeer>> = _peers

	private val transferMap = ConcurrentHashMap<String, TransferProgress>()
	private val _transfers = MutableStateFlow<List<TransferProgress>>(emptyList())
	val transfers: StateFlow<List<TransferProgress>> = _transfers

	private val _incoming = MutableStateFlow<List<IncomingRequest>>(emptyList())
	val incoming: StateFlow<List<IncomingRequest>> = _incoming

	private val _events = MutableSharedFlow<DeviceEvent>(extraBufferCapacity = 32)
	val events: SharedFlow<DeviceEvent> = _events

	private val controls = ConcurrentHashMap<String, TransferControl>()
	private var discovery: PeerDiscovery? = null
	private var server: TransferServer? = null

	@Volatile
	private var running = false

	val listenPort: Int get() = server?.port ?: 0

	fun start() {
		if (running) return
		running = true

		if (settings.value.deviceName.isNotBlank()) identity.deviceName = settings.value.deviceName

		val transferServer = TransferServer(
			me = identity,
			sinkFactory = sinkFactory,
			isTrusted = { fingerprint -> trustStore.isTrusted(fingerprint) },
			onIncoming = { request ->
				_incoming.value = _incoming.value + request
				_events.tryEmit(DeviceEvent.Incoming(request))
			},
			onProgress = { progress -> publishTransfer(progress) },
			onTrust = { peer ->
				trustStore.add(peer)
				discovery?.refreshTrust()
				_events.tryEmit(DeviceEvent.PeerTrusted(peer.name))
			}
		)
		server = transferServer
		transferServer.start(scope)

		val peerDiscovery = PeerDiscovery(
			me = {
				Announce(
					id = identity.deviceId,
					name = identity.deviceName,
					platform = identity.platform,
					port = transferServer.port,
					fp = identity.fingerprint
				)
			},
			isTrusted = { fingerprint -> trustStore.isTrusted(fingerprint) },
			scope = scope
		)
		discovery = peerDiscovery
		scope.launch {
			peerDiscovery.peers.collect { list -> _peers.value = list }
		}
		peerDiscovery.start()
		KokaLog.d("device", "KokaDrop запущен как ${identity.deviceName} (${identity.platform})")
	}

	fun stop() {
		running = false
		discovery?.stop()
		discovery = null
		server?.stop()
		server = null
		_peers.value = emptyList()
	}

	/** Отправить файлы/папки. Если peerId не задан — используется устройство по умолчанию. */
	fun send(sources: List<OutgoingSource>, peerId: String? = null): String? {
		if (sources.isEmpty()) return null
		if (!running) start()
		val peer = resolvePeer(peerId)
		if (peer == null) {
			_events.tryEmit(DeviceEvent.Failed("В сети нет доступных устройств KokaDrop"))
			return null
		}
		val transferId = UUID.randomUUID().toString()
		val control = TransferControl()
		controls[transferId] = control
		publishTransfer(
			TransferProgress(
				id = transferId,
				peerName = peer.name,
				direction = TransferDirection.SEND,
				state = TransferState.PREPARING,
				bytesTotal = sources.sumOf { it.size },
				filesTotal = sources.size
			)
		)
		scope.launch {
			val result = try {
				TransferSender(identity).send(
					transferId = transferId,
					host = peer.host,
					port = peer.port,
					peerName = peer.name,
					sources = sources,
					control = control,
					onProgress = { progress -> publishTransfer(progress) }
				)
			} catch (e: Exception) {
				TransferResult.Failure(e.message ?: "Ошибка передачи")
			}
			controls.remove(transferId)
			when (result) {
				is TransferResult.Success -> {
					val current = transferMap[transferId]
					if (current != null) _events.tryEmit(DeviceEvent.Completed(current))
				}

				is TransferResult.Failure -> _events.tryEmit(DeviceEvent.Failed(result.message))
				is TransferResult.Rejected -> _events.tryEmit(DeviceEvent.Failed(result.message))
				TransferResult.Canceled -> Unit
			}
		}
		return transferId
	}

	/** Подтвердить или отклонить входящую передачу. */
	fun respond(incomingId: String, accepted: Boolean) {
		val request = _incoming.value.firstOrNull { it.id == incomingId } ?: return
		if (accepted) request.accept() else request.reject()
		_incoming.value = _incoming.value.filterNot { it.id == incomingId }
	}

	fun pauseOrResume(transferId: String) {
		val progress = transferMap[transferId] ?: return
		if (progress.direction == TransferDirection.SEND) {
			val control = controls[transferId] ?: return
			control.togglePause()
			publishTransfer(
				progress.copy(
					state = if (control.paused) TransferState.PAUSED else TransferState.RUNNING,
					message = if (control.paused) "Пауза" else ""
				)
			)
		} else {
			if (progress.state == TransferState.PAUSED) {
				server?.resume(transferId)
				publishTransfer(progress.copy(state = TransferState.RUNNING, message = ""))
			} else {
				server?.pause(transferId)
				publishTransfer(progress.copy(state = TransferState.PAUSED, message = "Пауза"))
			}
		}
	}

	fun cancel(transferId: String) {
		controls[transferId]?.canceled = true
		server?.cancel(transferId)
		val progress = transferMap[transferId]
		if (progress != null && progress.direction == TransferDirection.RECEIVE) {
			publishTransfer(progress.copy(state = TransferState.CANCELED, message = "Отменено"))
		}
	}

	fun clearFinished() {
		transferMap.entries.removeAll { entry ->
			val state = entry.value.state
			state == TransferState.DONE || state == TransferState.CANCELED || state == TransferState.FAILED
		}
		_transfers.value = transferMap.values.sortedByDescending { it.startedAt }
	}

	fun trustPeer(peer: PeerInfo) {
		trustStore.add(peer)
		discovery?.refreshTrust()
		_events.tryEmit(DeviceEvent.PeerTrusted(peer.name))
	}

	fun updateSettings(transform: (AppSettings) -> AppSettings) {
		val next = settingsStore.update(transform)
		if (next.deviceName.isNotBlank()) identity.deviceName = next.deviceName
		if (running) discovery?.probe()
	}

	fun setDefaultPeer(peerId: String) {
		updateSettings { it.copy(defaultPeerId = peerId) }
	}

	/** Повторно объявить себя в сети (например, после смены имени). */
	fun announceNow() {
		discovery?.probe()
	}

	private fun resolvePeer(peerId: String?): DiscoveredPeer? {
		val list = _peers.value
		if (list.isEmpty()) return null
		if (peerId != null) return list.firstOrNull { it.id == peerId }
		val preferred = settings.value.defaultPeerId
		if (preferred.isNotEmpty()) {
			list.firstOrNull { it.id == preferred }?.let { return it }
		}
		return list.firstOrNull { it.trusted } ?: list.firstOrNull()
	}

	private fun publishTransfer(progress: TransferProgress) {
		transferMap[progress.id] = progress
		_transfers.value = transferMap.values.sortedByDescending { it.startedAt }
	}
}
