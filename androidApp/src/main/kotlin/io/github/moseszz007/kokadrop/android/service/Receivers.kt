package io.github.moseszz007.kokadrop.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.moseszz007.kokadrop.android.KokaAndroid
import io.github.moseszz007.kokadrop.core.KokaLog

/**
 * Автозапуск приёмника после перезагрузки и после обновления приложения.
 * Сервис поднимается в foreground, поэтому Android не убивает его сразу.
 */
class BootReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		when (intent.action) {
			Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
				try {
					KokaAndroid.init(context)
					if (!KokaAndroid.device.settings.value.startOnBoot) return
					KokaService.start(context)
				} catch (e: Exception) {
					KokaLog.e("boot", "Не удалось запустить KokaDrop после перезагрузки", e)
				}
			}
		}
	}
}

/** Кнопки «Принять» / «Отклонить» прямо в уведомлении. */
class NotificationActionReceiver : BroadcastReceiver() {
	override fun onReceive(context: Context, intent: Intent) {
		val requestId = intent.getStringExtra(EXTRA_ID) ?: return
		KokaAndroid.init(context)
		KokaAndroid.device.respond(requestId, intent.action == ACTION_ACCEPT)
		Notifications.cancelIncoming(context)
	}

	companion object {
		const val ACTION_ACCEPT = "io.github.moseszz007.kokadrop.action.ACCEPT"
		const val ACTION_REJECT = "io.github.moseszz007.kokadrop.action.REJECT"
		const val EXTRA_ID = "request_id"
	}
}
