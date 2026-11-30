package io.github.moseszz007.kokadrop.android.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.moseszz007.kokadrop.android.KokaAndroid
import io.github.moseszz007.kokadrop.core.KokaLog
import io.github.moseszz007.kokadrop.core.TransferState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground-сервис KokaDrop.
 *
 * Держит ядро запущенным, пока пользователь не выключит приём:
 *  - постоянное уведомление (обязательно для foreground-сервиса);
 *  - Wi-Fi multicast lock, иначе Android блокирует UDP-поиск устройств;
 *  - пробуждение CPU на время передачи;
 *  - при подключении к новой сети заново объявляет устройство.
 *
 * На Android 14+ используется тип specialUse — system разрешает запуск из BOOT_COMPLETED
 * только для разрешённых типов (dataSync там ограничен).
 */
class KokaService : Service() {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
	private var multicastLock: WifiManager.MulticastLock? = null
	private var wakeLock: PowerManager.WakeLock? = null
	private var networkCallback: ConnectivityManager.NetworkCallback? = null

	override fun onCreate() {
		super.onCreate()
		KokaAndroid.init(this)
		startAsForeground("Готов к приёму файлов")
		acquireMulticast()
		KokaAndroid.device.start()
		observe()
		registerNetworkCallback()
	}

	override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
		KokaAndroid.init(this)
		KokaAndroid.device.start()
		return START_STICKY
	}

	override fun onBind(intent: Intent?): IBinder? = null

	override fun onDestroy() {
		KokaAndroid.device.stop()
		releaseLocks()
		scope.cancel()
		super.onDestroy()
	}

	private fun startAsForeground(text: String) {
		val notification = Notifications.serviceNotification(this, text)
		try {
			when {
				Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
					ServiceCompat.startForeground(
						this,
						Notifications.SERVICE_ID,
						notification,
						ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
					)
				}

				Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
					ServiceCompat.startForeground(
						this,
						Notifications.SERVICE_ID,
						notification,
						ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
					)
				}

				else -> startForeground(Notifications.SERVICE_ID, notification)
			}
		} catch (e: Exception) {
			KokaLog.e("service", "Не удалось перейти в foreground", e)
		}
	}

	private fun acquireMulticast() {
		try {
			val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
			val lock = wifi.createMulticastLock("KokaDrop-discovery")
			lock.setReferenceCounted(false)
			lock.acquire()
			multicastLock = lock
		} catch (e: Exception) {
			KokaLog.e("service", "MulticastLock недоступен", e)
		}
	}

	private fun acquireWake() {
		if (wakeLock?.isHeld == true) return
		try {
			val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
			val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KokaDrop:transfer")
			lock.setReferenceCounted(false)
			lock.acquire(15 * 60 * 1000L)
			wakeLock = lock
		} catch (e: Exception) {
			KokaLog.e("service", "WakeLock недоступен", e)
		}
	}

	private fun releaseLocks() {
		try {
			if (wakeLock?.isHeld == true) wakeLock?.release()
		} catch (_: Exception) {
		}
		wakeLock = null
		try {
			if (multicastLock?.isHeld == true) multicastLock?.release()
		} catch (_: Exception) {
		}
		multicastLock = null
		try {
			networkCallback?.let { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it) }
		} catch (_: Exception) {
		}
		networkCallback = null
	}

	private fun observe() {
		scope.launch {
			KokaAndroid.device.peers.collect { peers ->
				val text = if (peers.isEmpty()) "Ищем устройства в локальной сети…" else "Устройств рядом: ${peers.size}"
				Notifications.updateService(this@KokaService, text)
			}
		}
		scope.launch {
			KokaAndroid.device.incoming.collect { requests ->
				val pending = requests.firstOrNull { !it.isDecided } ?: return@collect
				Notifications.showIncoming(this@KokaService, pending)
			}
		}
		scope.launch {
			KokaAndroid.device.transfers.collect { transfers ->
				val active = transfers.firstOrNull {
					it.state == TransferState.RUNNING || it.state == TransferState.WAITING
				}
				if (active != null) {
					acquireWake()
					Notifications.updateProgress(this@KokaService, active)
				} else {
					try {
						if (wakeLock?.isHeld == true) wakeLock?.release()
					} catch (_: Exception) {
					}
				}
			}
		}
	}

	private fun registerNetworkCallback() {
		try {
			val manager = getSystemService(ConnectivityManager::class.java) ?: return
			val callback = object : ConnectivityManager.NetworkCallback() {
				override fun onAvailable(network: Network) {
					KokaAndroid.device.announceNow()
				}
			}
			manager.registerDefaultNetworkCallback(callback)
			networkCallback = callback
		} catch (e: Exception) {
			KokaLog.e("service", "Не удалось подписаться на сеть", e)
		}
	}

	companion object {
		/** Запустить сервис (безопасно вызывать из Activity и из BootReceiver). */
		fun start(context: Context) {
			val intent = Intent(context, KokaService::class.java)
			try {
				ContextCompat.startForegroundService(context, intent)
			} catch (e: Exception) {
				KokaLog.e("service", "Не удалось запустить сервис", e)
			}
		}

		fun stop(context: Context) {
			try {
				context.stopService(Intent(context, KokaService::class.java))
			} catch (_: Exception) {
			}
		}
	}
}
