package io.github.moseszz007.kokadrop.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.moseszz007.kokadrop.android.MainActivity
import io.github.moseszz007.kokadrop.android.R
import io.github.moseszz007.kokadrop.core.IncomingRequest
import io.github.moseszz007.kokadrop.core.TransferDirection
import io.github.moseszz007.kokadrop.core.TransferProgress

/** Уведомления KokaDrop: постоянное (сервис) и запросы на приём. */
object Notifications {

	const val CHANNEL_SERVICE = "kokadrop_service"
	const val CHANNEL_INCOMING = "kokadrop_incoming"
	const val SERVICE_ID = 101
	const val INCOMING_ID = 102

	fun ensureChannels(context: Context) {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
		val manager = context.getSystemService(NotificationManager::class.java) ?: return

		val service = NotificationChannel(
			CHANNEL_SERVICE,
			context.getString(R.string.channel_service),
			NotificationManager.IMPORTANCE_LOW
		).apply {
			description = context.getString(R.string.channel_service_desc)
			setShowBadge(false)
		}

		val incoming = NotificationChannel(
			CHANNEL_INCOMING,
			context.getString(R.string.channel_incoming),
			NotificationManager.IMPORTANCE_HIGH
		).apply {
			description = context.getString(R.string.channel_incoming_desc)
		}

		manager.createNotificationChannel(service)
		manager.createNotificationChannel(incoming)
	}

	fun serviceNotification(context: Context, text: String): Notification {
		ensureChannels(context)
		return NotificationCompat.Builder(context, CHANNEL_SERVICE)
			.setSmallIcon(R.drawable.ic_stat_koka)
			.setContentTitle("KokaDrop")
			.setContentText(text)
			.setOngoing(true)
			.setSilent(true)
			.setOnlyAlertOnce(true)
			.setPriority(NotificationCompat.PRIORITY_LOW)
			.setContentIntent(openIntent(context))
			.build()
	}

	fun updateService(context: Context, text: String) {
		notifySafe(context, SERVICE_ID, serviceNotification(context, text))
	}

	fun updateProgress(context: Context, progress: TransferProgress) {
		ensureChannels(context)
		val title = if (progress.direction == TransferDirection.SEND) "Отправка" else "Приём"
		val notification = NotificationCompat.Builder(context, CHANNEL_SERVICE)
			.setSmallIcon(R.drawable.ic_stat_koka)
			.setContentTitle("$title: ${progress.peerName}")
			.setContentText(
				"${formatBytes(progress.bytesDone)} из ${formatBytes(progress.bytesTotal)} · ${formatBytes(progress.speedBps)}/с"
			)
			.setProgress(100, (progress.fraction * 100).toInt(), false)
			.setOngoing(true)
			.setSilent(true)
			.setOnlyAlertOnce(true)
			.setPriority(NotificationCompat.PRIORITY_LOW)
			.setContentIntent(openIntent(context))
			.build()
		notifySafe(context, SERVICE_ID, notification)
	}

	fun showIncoming(context: Context, request: IncomingRequest) {
		ensureChannels(context)

		val acceptIntent = Intent(context, NotificationActionReceiver::class.java).apply {
			action = NotificationActionReceiver.ACTION_ACCEPT
			putExtra(NotificationActionReceiver.EXTRA_ID, request.id)
		}
		val rejectIntent = Intent(context, NotificationActionReceiver::class.java).apply {
			action = NotificationActionReceiver.ACTION_REJECT
			putExtra(NotificationActionReceiver.EXTRA_ID, request.id)
		}

		val accept = PendingIntent.getBroadcast(context, 11, acceptIntent, immutable())
		val reject = PendingIntent.getBroadcast(context, 12, rejectIntent, immutable())

		val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING)
			.setSmallIcon(R.drawable.ic_stat_koka)
			.setContentTitle("${request.peer.name} отправляет файлы")
			.setContentText(
				"${request.manifest.files.size} файл(ов) · ${formatBytes(request.manifest.totalBytes)}"
			)
			.setPriority(NotificationCompat.PRIORITY_HIGH)
			.setAutoCancel(true)
			.addAction(0, "Принять", accept)
			.addAction(0, "Отклонить", reject)
			.setContentIntent(openIntent(context))
			.build()

		notifySafe(context, INCOMING_ID, notification)
	}

	fun cancelIncoming(context: Context) {
		try {
			NotificationManagerCompat.from(context).cancel(INCOMING_ID)
		} catch (_: Exception) {
		}
	}

	private fun openIntent(context: Context): PendingIntent {
		val intent = Intent(context, MainActivity::class.java).apply {
			flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
		}
		return PendingIntent.getActivity(context, 0, intent, immutable())
	}

	private fun immutable(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

	private fun notifySafe(context: Context, id: Int, notification: Notification) {
		try {
			NotificationManagerCompat.from(context).notify(id, notification)
		} catch (_: SecurityException) {
			// пользователь запретил уведомления — приём всё равно работает
		}
	}

	private fun formatBytes(bytes: Long): String {
		if (bytes < 1024) return "$bytes Б"
		val kb = bytes / 1024.0
		if (kb < 1024) return String.format("%.0f КБ", kb)
		val mb = kb / 1024.0
		if (mb < 1024) return String.format("%.1f МБ", mb)
		return String.format("%.2f ГБ", mb / 1024.0)
	}
}
