package io.github.moseszz007.kokadrop.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.github.moseszz007.kokadrop.android.service.KokaService
import io.github.moseszz007.kokadrop.android.ui.HomeScreen
import io.github.moseszz007.kokadrop.android.ui.KokaAndroidTheme

/**
 * Единственная Activity KokaDrop.
 * Принимает файлы из системного меню «Поделиться» и показывает компактный экран.
 */
class MainActivity : ComponentActivity() {

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		KokaAndroid.init(this)
		handleShareIntent(intent)
		KokaService.start(this)

		setContent {
			KokaAndroidTheme {
				HomeScreen(KokaAndroid.device)
			}
		}

		requestNotificationPermission()
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		handleShareIntent(intent)
	}

	private fun handleShareIntent(intent: Intent?) {
		if (intent == null) return
		val uris: List<Uri> = when (intent.action) {
			Intent.ACTION_SEND -> {
				@Suppress("DEPRECATION")
				val single = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
				if (single != null) listOf(single) else emptyList()
			}

			Intent.ACTION_SEND_MULTIPLE -> {
				@Suppress("DEPRECATION")
				intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList()
			}

			else -> emptyList()
		}
		if (uris.isNotEmpty()) {
			KokaAndroid.pendingShares.value = uris
		}
	}

	private fun requestNotificationPermission() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
		val permission = Manifest.permission.POST_NOTIFICATIONS
		if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) return
		ActivityCompat.requestPermissions(this, arrayOf(permission), 7)
	}
}
