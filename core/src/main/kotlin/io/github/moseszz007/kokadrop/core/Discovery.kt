package io.github.moseszz007.kokadrop.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

/** Устройство, найденное в локальной сети. */
data class DiscoveredPeer(
	val id: String,
	val name: String,
	val platform: String,
	val host: String,
	val port: Int,
	val fingerprint: String,
	val trusted: Boolean,
	val lastSeen: Long
) {
	val isAndroid: Boolean get() = platform == KokaConfig.PLATFORM_ANDROID
	val isWindows: Boolean get() = platform == KokaConfig.PLATFORM_WINDOWS
}

/**
 * Поиск устройств KokaDrop: UDP-мультикаст 239.255.42.99:47821.
 *
 * Почему мультикаст, а не mDNS: на Windows и Android он работает без установки
 * Bonjour, не требует прав и одинаково ведёт себя в обеих ОС. Дополнительно
 * отправляется широковещательный пакет на 255.255.255.255 — на случай, если
 * маршрутизатор режет мультикаст.
 */
class PeerDiscovery(
	private val me: () -> Announce,
	private val isTrusted: (String) -> Boolean,
	private val scope: CoroutineScope
) {
	private val found = ConcurrentHashMap<String, DiscoveredPeer>()
	private val _peers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
	val peers: StateFlow<List<DiscoveredPeer>> = _peers

	private var socket: MulticastSocket? = null
	private var job: Job? = null

	@Volatile
	private var running = false

	fun start() {
		if (running) return
		val discoverySocket = try {
			MulticastSocket(KokaConfig.DISCOVERY_PORT).apply {
				timeToLive = 1
				loopbackMode = false // не отключаем loopback: так два экземпляра на одном ПК видят друг друга
				broadcast = true
				soTimeout = 1000
			}
		} catch (e: Exception) {
			KokaLog.e("discovery", "Не удалось открыть UDP-порт ${KokaConfig.DISCOVERY_PORT}", e)
			return
		}
		socket = discoverySocket
		joinGroups(discoverySocket)
		running = true
		job = scope.launch(Dispatchers.IO) {
			launch { receiveLoop(discoverySocket) }
			launch { announceLoop() }
		}
		probe()
		KokaLog.d("discovery", "Поиск устройств запущен")
	}

	fun stop() {
		running = false
		job?.cancel()
		job = null
		try {
			socket?.close()
		} catch (_: Exception) {
		}
		socket = null
		found.clear()
		_peers.value = emptyList()
	}

	/** Опросить сеть прямо сейчас (после старта или смены порта). */
	fun probe() {
		val self = me()
		send(KokaJson.encodeToString(Announce.serializer(), self.copy(kind = "probe")).toByteArray(Charsets.UTF_8))
		send(KokaJson.encodeToString(Announce.serializer(), self).toByteArray(Charsets.UTF_8))
	}

	/** Пересчитать доверенность после изменения списка доверия. */
	fun refreshTrust() {
		_peers.value = found.values
			.map { it.copy(trusted = isTrusted(it.fingerprint)) }
			.sortedBy { it.name.lowercase() }
	}

	private fun joinGroups(discoverySocket: MulticastSocket) {
		val group = InetAddress.getByName(KokaConfig.DISCOVERY_GROUP)
		var joined = 0
		try {
			for (iface in NetworkInterface.getNetworkInterfaces().toList()) {
				try {
					if (!iface.isUp || iface.isLoopback || !iface.supportsMulticast()) continue
					discoverySocket.joinGroup(InetSocketAddress(group, KokaConfig.DISCOVERY_PORT), iface)
					joined++
				} catch (_: Exception) {
				}
			}
			if (joined == 0) {
				discoverySocket.joinGroup(group)
			}
		} catch (e: Exception) {
			KokaLog.e("discovery", "Не удалось войти в мультикаст-группу", e)
		}
	}

	private suspend fun receiveLoop(discoverySocket: MulticastSocket) {
		val buffer = ByteArray(2048)
		val packet = DatagramPacket(buffer, buffer.size)
		while (running && scope.isActive) {
			try {
				packet.setLength(buffer.size)
				discoverySocket.receive(packet)
				val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
				val announce = KokaJson.decodeFromString(Announce.serializer(), text)
				handleAnnounce(announce, packet.address)
			} catch (_: SocketTimeoutException) {
				// тишина в сети — это нормально
			} catch (e: Exception) {
				if (running) KokaLog.e("discovery", "Ошибка приёма анонса", e)
			}
		}
	}

	private suspend fun announceLoop() {
		while (running && scope.isActive) {
			send(KokaJson.encodeToString(Announce.serializer(), me()).toByteArray(Charsets.UTF_8))
			purgeStale()
			delay(KokaConfig.ANNOUNCE_INTERVAL_MS)
		}
	}

	private fun handleAnnounce(announce: Announce, address: InetAddress) {
		val self = me()
		if (announce.id == self.id) return
		if (announce.port <= 0 || announce.port > 65535) return
		if (announce.kind == "probe") {
			sendTo(KokaJson.encodeToString(Announce.serializer(), self).toByteArray(Charsets.UTF_8), address)
			return
		}
		val host = address.hostAddress ?: return
		found[announce.id] = DiscoveredPeer(
			id = announce.id,
			name = announce.name.ifBlank { "KokaDrop" },
			platform = announce.platform,
			host = host,
			port = announce.port,
			fingerprint = announce.fp,
			trusted = isTrusted(announce.fp),
			lastSeen = System.currentTimeMillis()
		)
		_peers.value = found.values
			.sortedBy { it.name.lowercase() }
			.toList()
	}

	private fun purgeStale() {
		val now = System.currentTimeMillis()
		var changed = false
		for ((id, peer) in found) {
			if (now - peer.lastSeen > KokaConfig.PEER_TTL_MS) {
				found.remove(id)
				changed = true
			}
		}
		if (changed) {
			_peers.value = found.values.sortedBy { it.name.lowercase() }
		}
	}

	private fun send(data: ByteArray) {
		try {
			sendTo(data, InetAddress.getByName(KokaConfig.DISCOVERY_GROUP))
			try {
				sendTo(data, InetAddress.getByName("255.255.255.255"))
			} catch (_: Exception) {
			}
		} catch (e: Exception) {
			if (running) KokaLog.e("discovery", "Ошибка отправки анонса", e)
		}
	}

	private fun sendTo(data: ByteArray, address: InetAddress) {
		val discoverySocket = socket ?: return
		val packet = DatagramPacket(data, data.size, address, KokaConfig.DISCOVERY_PORT)
		discoverySocket.send(packet)
	}
}
