package io.github.moseszz007.kokadrop.android

import android.content.Context
import android.net.Uri
import android.os.Build
import io.github.moseszz007.kokadrop.android.storage.AndroidIncomingSink
import io.github.moseszz007.kokadrop.android.storage.AndroidSources
import io.github.moseszz007.kokadrop.core.IdentityStore
import io.github.moseszz007.kokadrop.core.KokaConfig
import io.github.moseszz007.kokadrop.core.KokaDevice
import io.github.moseszz007.kokadrop.core.SettingsStore
import io.github.moseszz007.kokadrop.core.TrustStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlinx.coroutines.launch

/**
 * Единственный экземпляр ядра KokaDrop в процессе Android.
 * Activity и foreground-сервис работают с одним и тем же устройством,
 * поэтому передача продолжается, даже когда интерфейс закрыт.
 */
object KokaAndroid {

	val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

	private lateinit var appContext: Context

	@Volatile
	private var initialized = false

	lateinit var device: KokaDevice
		private set

	/** Файлы, пришедшие из системного меню «Поделиться». */
	val pendingShares = MutableStateFlow<List<Uri>>(emptyList())

	fun init(context: Context) {
		if (initialized) return
		synchronized(this) {
			if (initialized) return
			val app = context.applicationContext
			appContext = app
			val dir = File(app.filesDir, "kokadrop").apply { mkdirs() }

			val settingsStore = SettingsStore(File(dir, "settings.json"))
			val trustStore = TrustStore(File(dir, "trusted.json"))
			val identity = IdentityStore(File(dir, "identity.json"))
				.loadOrCreate(defaultName(), KokaConfig.PLATFORM_ANDROID)

			device = KokaDevice(
				identity = identity,
				settingsStore = settingsStore,
				trustStore = trustStore,
				sinkFactory = { AndroidIncomingSink(app) },
				scope = scope
			)
			initialized = true
		}
	}

	/** Отправить выбранные в SAF файлы. */
	fun sendUris(uris: List<Uri>, peerId: String? = null) {
		if (!initialized || uris.isEmpty()) return
		pendingShares.value = emptyList()
		scope.launch {
			val sources = AndroidSources.fromUris(appContext, uris)
			if (sources.isNotEmpty()) device.send(sources, peerId)
		}
	}

	private fun defaultName(): String {
		val model = Build.MODEL ?: "Android"
		return model.trim().ifBlank { "Android" }
	}
}
