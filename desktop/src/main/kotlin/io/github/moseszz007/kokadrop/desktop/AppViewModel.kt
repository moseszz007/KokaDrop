package io.github.moseszz007.kokadrop.desktop

import io.github.moseszz007.kokadrop.core.AppSettings
import io.github.moseszz007.kokadrop.core.DeviceEvent
import io.github.moseszz007.kokadrop.core.FileIncomingSink
import io.github.moseszz007.kokadrop.core.IdentityStore
import io.github.moseszz007.kokadrop.core.KokaConfig
import io.github.moseszz007.kokadrop.core.KokaDevice
import io.github.moseszz007.kokadrop.core.SettingsStore
import io.github.moseszz007.kokadrop.core.Sources
import io.github.moseszz007.kokadrop.core.TrustStore
import io.github.moseszz007.kokadrop.desktop.platform.Autostart
import io.github.moseszz007.kokadrop.desktop.platform.DesktopTheme
import io.github.moseszz007.kokadrop.desktop.platform.SendToIntegration
import io.github.moseszz007.kokadrop.desktop.platform.TrayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser

/**
 * Состояние Windows-приложения и связка UI с ядром.
 * Вся логика сети живёт в KokaDevice, здесь только файловая система и настройки ОС.
 */
class AppViewModel(private val options: LaunchOptions) {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val appDir = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "KokaDrop")
	private val userHome = File(System.getProperty("user.home"))

	private val settingsStore = SettingsStore(File(appDir, "settings.json"))
	private val trustStore = TrustStore(File(appDir, "trusted.json"))
	private val identity = IdentityStore(File(appDir, "identity.json"))
		.loadOrCreate(defaultDeviceName(), KokaConfig.PLATFORM_WINDOWS)

	val device = KokaDevice(
		identity = identity,
		settingsStore = settingsStore,
		trustStore = trustStore,
		sinkFactory = { FileIncomingSink(currentSaveDir()) },
		scope = scope
	)

	private val _dragOver = MutableStateFlow(false)
	val dragOver: StateFlow<Boolean> = _dragOver

	private val _notice = MutableStateFlow<String?>(null)
	val notice: StateFlow<String?> = _notice

	private val _darkTheme = MutableStateFlow(DesktopTheme.isSystemDark())
	val darkTheme: StateFlow<Boolean> = _darkTheme

	private var noticeJob: Job? = null
	private var started = false

	fun start() {
		if (started) return
		started = true
		device.start()

		scope.launch {
			device.events.collect { event ->
				when (event) {
					is DeviceEvent.Completed -> notify("${event.progress.peerName}: передача завершена")
					is DeviceEvent.Failed -> notify(event.message)
					is DeviceEvent.PeerTrusted -> notify("Устройство «${event.name}» добавлено в доверенные")
					is DeviceEvent.Incoming -> Unit
				}
			}
		}
		scope.launch {
			device.peers.collect { peers ->
				TrayController.updateTooltip("KokaDrop · устройств в сети: ${peers.size}")
			}
		}

		if (options.sendPaths.isNotEmpty()) {
			scope.launch {
				delay(800) // даём discovery время найти устройства
				sendFiles(options.sendPaths)
			}
		}
	}

	fun dispose() {
		device.stop()
		scope.cancel()
		TrayController.uninstall()
	}

	fun setDragOver(value: Boolean) {
		_dragOver.value = value
	}

	fun sendFiles(files: List<File>, peerId: String? = null) {
		if (files.isEmpty()) return
		scope.launch {
			val sources = Sources.fromPaths(files)
			if (sources.isEmpty()) {
				notify("Нечего отправлять: файлы не найдены")
				return@launch
			}
			val transferId = device.send(sources, peerId)
			if (transferId == null) {
				notify("Устройство KokaDrop не найдено в локальной сети")
			}
		}
	}

	fun pickAndSend() {
		val chooser = JFileChooser().apply {
			isMultiSelectionEnabled = true
			fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
			dialogTitle = "Отправить через KokaDrop"
		}
		if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
			sendFiles(chooser.selectedFiles.toList())
		}
	}

	fun toggleTheme() {
		_darkTheme.value = !_darkTheme.value
	}

	fun saveSettings(transform: (AppSettings) -> AppSettings) {
		device.updateSettings(transform)
	}

	fun trayTooltip(): String = "KokaDrop · устройств в сети: ${device.peers.value.size}"

	fun isAutostartEnabled(): Boolean = Autostart.isEnabled()

	fun setAutostart(enabled: Boolean) = Autostart.setEnabled(enabled)

	fun isSendToInstalled(): Boolean = SendToIntegration.isInstalled()

	fun setSendTo(enabled: Boolean) {
		if (enabled) SendToIntegration.install() else SendToIntegration.remove()
	}

	private fun currentSaveDir(): File {
		val configured = settingsStore.settings.value.saveDir
		val dir = if (configured.isNotBlank()) File(configured) else File(userHome, "Downloads/KokaDrop")
		if (!dir.exists()) dir.mkdirs()
		return dir
	}

	private fun notify(message: String) {
		_notice.value = message
		noticeJob?.cancel()
		noticeJob = scope.launch {
			delay(4500)
			_notice.value = null
		}
	}

	private fun defaultDeviceName(): String = System.getenv("COMPUTERNAME") ?: "Windows PC"
}
