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
 * РЎРѕСЃС‚РѕСЏРЅРёРµ Windows-РїСЂРёР»РѕР¶РµРЅРёСЏ Рё СЃРІСЏР·РєР° UI СЃ СЏРґСЂРѕРј.
 * Р’СЃСЏ Р»РѕРіРёРєР° СЃРµС‚Рё Р¶РёРІС‘С‚ РІ KokaDevice, Р·РґРµСЃСЊ С‚РѕР»СЊРєРѕ С„Р°Р№Р»РѕРІР°СЏ СЃРёСЃС‚РµРјР° Рё РЅР°СЃС‚СЂРѕР№РєРё РћРЎ.
 */
class AppViewModel(private val options: LaunchOptions) {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val appDir = options.dataDir
		?: File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "KokaDrop")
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
	private var dragResetJob: Job? = null
	private var started = false

	/** Файлы, присланные вторым экземпляром процесса. */
	private val _externalFiles = MutableStateFlow<List<File>>(emptyList())
	val externalFiles: StateFlow<List<File>> = _externalFiles

	/** Запрос показать окно (повторный запуск ярлыка). */
	private val _focusRequest = MutableStateFlow(0)
	val focusRequest: StateFlow<Int> = _focusRequest

	fun submitExternal(files: List<File>) {
		if (files.isNotEmpty()) _externalFiles.value = files
		_focusRequest.value = _focusRequest.value + 1
	}

	fun clearExternal() {
		_externalFiles.value = emptyList()
	}

	fun start() {
		if (started) return
		started = true
		device.start()

		scope.launch {
			device.events.collect { event ->
				when (event) {
					is DeviceEvent.Completed -> notify("${event.progress.peerName}: РїРµСЂРµРґР°С‡Р° Р·Р°РІРµСЂС€РµРЅР°")
					is DeviceEvent.Failed -> notify(event.message)
					is DeviceEvent.PeerTrusted -> notify("РЈСЃС‚СЂРѕР№СЃС‚РІРѕ В«${event.name}В» РґРѕР±Р°РІР»РµРЅРѕ РІ РґРѕРІРµСЂРµРЅРЅС‹Рµ")
					is DeviceEvent.Incoming -> Unit
				}
			}
		}
		scope.launch {
			device.peers.collect { peers ->
				TrayController.updateTooltip("KokaDrop В· СѓСЃС‚СЂРѕР№СЃС‚РІ РІ СЃРµС‚Рё: ${peers.size}")
			}
		}

		if (options.sendPaths.isNotEmpty()) {
			scope.launch {
				delay(800) // РґР°С‘Рј discovery РІСЂРµРјСЏ РЅР°Р№С‚Рё СѓСЃС‚СЂРѕР№СЃС‚РІР°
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
		if (!value) {
			dragResetJob?.cancel()
			dragResetJob = null
			_dragOver.value = false
			return
		}
		_dragOver.value = true
		// Страховка: если dragExit не придёт (бывает при отпускании за окном),
		// подсветка гаснет сама. dragOver обновляет таймер каждые ~100 мс.
		dragResetJob?.cancel()
		dragResetJob = scope.launch {
			delay(1200)
			_dragOver.value = false
		}
	}

	fun sendFiles(files: List<File>, peerId: String? = null) {
		if (files.isEmpty()) return
		scope.launch {
			val sources = Sources.fromPaths(files)
			if (sources.isEmpty()) {
				notify("РќРµС‡РµРіРѕ РѕС‚РїСЂР°РІР»СЏС‚СЊ: С„Р°Р№Р»С‹ РЅРµ РЅР°Р№РґРµРЅС‹")
				return@launch
			}
			val transferId = device.send(sources, peerId)
			if (transferId == null) {
				notify("РЈСЃС‚СЂРѕР№СЃС‚РІРѕ KokaDrop РЅРµ РЅР°Р№РґРµРЅРѕ РІ Р»РѕРєР°Р»СЊРЅРѕР№ СЃРµС‚Рё")
			}
		}
	}

	fun pickAndSend() {
		val chooser = JFileChooser().apply {
			isMultiSelectionEnabled = true
			fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
			dialogTitle = "РћС‚РїСЂР°РІРёС‚СЊ С‡РµСЂРµР· KokaDrop"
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

	fun trayTooltip(): String = "KokaDrop В· СѓСЃС‚СЂРѕР№СЃС‚РІ РІ СЃРµС‚Рё: ${device.peers.value.size}"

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
