package io.github.moseszz007.kokadrop.android.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.moseszz007.kokadrop.android.KokaAndroid
import io.github.moseszz007.kokadrop.core.AppSettings
import io.github.moseszz007.kokadrop.core.DiscoveredPeer
import io.github.moseszz007.kokadrop.core.KokaDevice
import io.github.moseszz007.kokadrop.core.TransferDirection
import io.github.moseszz007.kokadrop.core.TransferProgress
import io.github.moseszz007.kokadrop.core.TransferState
import java.util.Locale

/** Главный экран Android-клиента. */
@Composable
fun HomeScreen(device: KokaDevice) {
	val peers by device.peers.collectAsState()
	val transfers by device.transfers.collectAsState()
	val incoming by device.incoming.collectAsState()
	val settings by device.settings.collectAsState()
	val pending by KokaAndroid.pendingShares.collectAsState()

	var showSettings by remember { mutableStateOf(false) }
	val context = LocalContext.current

	val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
		if (uris.isNotEmpty()) {
			val target = settings.defaultPeerId.ifEmpty { peers.firstOrNull()?.id ?: "" }
			KokaAndroid.sendUris(uris, if (target.isEmpty()) null else target)
		}
	}

	// Файлы из «Поделиться» уходят автоматически, как только появилось устройство.
	LaunchedEffect(pending, peers.size) {
		if (pending.isNotEmpty() && peers.isNotEmpty()) {
			val target = settings.defaultPeerId.ifEmpty { peers.first().id }
			KokaAndroid.sendUris(pending, target)
		}
	}

	Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
		Column(Modifier.fillMaxSize().padding(16.dp)) {
			Header(onSettings = { showSettings = true })
			Spacer(Modifier.height(14.dp))

			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Button(
					onClick = { picker.launch(arrayOf("*/*")) },
					modifier = Modifier.weight(1f),
					shape = RoundedCornerShape(12.dp)
				) {
					Text("Отправить файлы", fontSize = 13.sp)
				}
				OutlinedButton(onClick = { device.announceNow() }, shape = RoundedCornerShape(12.dp)) {
					Text("Обновить", fontSize = 13.sp)
				}
			}

			Spacer(Modifier.height(14.dp))

			LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				if (pending.isNotEmpty()) {
					item {
						PendingCard(
							count = pending.size,
							onSend = {
								val target = settings.defaultPeerId.ifEmpty { peers.firstOrNull()?.id ?: "" }
								if (target.isNotEmpty()) KokaAndroid.sendUris(pending, target)
							},
							onClear = { KokaAndroid.pendingShares.value = emptyList() }
						)
					}
				}

				item { SectionTitle("Устройства рядом", if (peers.isEmpty()) "поиск…" else "${peers.size}") }
				if (peers.isEmpty()) {
					item { Hint("Убедитесь, что компьютер и телефон в одной Wi-Fi сети и KokaDrop запущен на обоих.") }
				}
				items(peers, key = { it.id }) { peer ->
					PeerCard(
						peer = peer,
						selected = peer.id == settings.defaultPeerId ||
							(settings.defaultPeerId.isEmpty() && peer.id == peers.firstOrNull()?.id),
						onClick = { device.setDefaultPeer(peer.id) }
					)
				}

				item { SectionTitle("Передачи", if (transfers.isEmpty()) "" else "${transfers.size}") }
				if (transfers.isEmpty()) {
					item { Hint("Здесь появится прогресс: скорость, объём и оставшееся время.") }
				}
				items(transfers, key = { it.id }) { progress ->
					TransferCard(
						progress = progress,
						onPause = { device.pauseOrResume(progress.id) },
						onCancel = { device.cancel(progress.id) }
					)
				}
			}
		}

		val request = incoming.firstOrNull()
		if (request != null) {
			AlertDialog(
				onDismissRequest = { device.respond(request.id, false) },
				title = { Text("Входящая передача") },
				text = {
					Column {
						Text("${request.peer.name} отправляет ${request.manifest.files.size} файл(ов)")
						Spacer(Modifier.height(6.dp))
						Text(
							formatBytes(request.manifest.totalBytes),
							fontSize = 12.sp,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
						Spacer(Modifier.height(6.dp))
						Text(
							"Код сверки: ${request.sas}",
							fontSize = 12.sp,
							color = MaterialTheme.colorScheme.onSurfaceVariant
						)
					}
				},
				confirmButton = {
					TextButton(onClick = { device.respond(request.id, true) }) { Text("Принять") }
				},
				dismissButton = {
					TextButton(onClick = { device.respond(request.id, false) }) { Text("Отклонить") }
				}
			)
		}

		if (showSettings) {
			SettingsDialog(
				settings = settings,
				onDismiss = { showSettings = false },
				onSave = { next ->
					device.updateSettings { next }
					showSettings = false
				},
				onBattery = { requestIgnoreBatteryOptimizations(context) }
			)
		}
	}
}

@Composable
private fun Header(onSettings: () -> Unit) {
	val colors = LocalKokaColors.current
	Row(verticalAlignment = Alignment.CenterVertically) {
		Box(
			Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(colors.accent),
			contentAlignment = Alignment.Center
		) {
			KokaLogo(size = 21.dp, tint = colors.onAccent)
		}
		Spacer(Modifier.width(10.dp))
		Column(Modifier.weight(1f)) {
			Text("KokaDrop", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
			Text("приём работает в фоне", fontSize = 11.sp, color = colors.muted)
		}
		Box(
			Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onSettings),
			contentAlignment = Alignment.Center
		) {
			Text("⚙", fontSize = 18.sp, color = colors.muted)
		}
	}
}

@Composable
private fun SectionTitle(title: String, trailing: String) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
		if (trailing.isNotEmpty()) {
			Text(trailing, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
	}
}

@Composable
private fun Hint(text: String) {
	Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
		Text(
			text,
			modifier = Modifier.padding(12.dp),
			fontSize = 12.sp,
			color = MaterialTheme.colorScheme.onSurfaceVariant
		)
	}
}

@Composable
private fun PendingCard(count: Int, onSend: () -> Unit, onClear: () -> Unit) {
	Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))) {
		Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
			Text("Из меню «Поделиться»: $count файл(ов)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
			Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				TextButton(onClick = onSend) { Text("Отправить", fontSize = 12.sp) }
				TextButton(onClick = onClear) { Text("Сбросить", fontSize = 12.sp) }
			}
		}
	}
}

@Composable
private fun PeerCard(peer: DiscoveredPeer, selected: Boolean, onClick: () -> Unit) {
	Card(
		modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
		colors = CardDefaults.cardColors(
			containerColor = if (selected) LocalKokaColors.current.accent.copy(alpha = 0.05f)
			else LocalKokaColors.current.surface
		)
	) {
		val colors = LocalKokaColors.current
		Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
			Box(
				Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(colors.surfaceAlt),
				contentAlignment = Alignment.Center
			) {
				Text(
					if (peer.isAndroid) "A" else "W",
					fontSize = 13.sp,
					fontWeight = FontWeight.SemiBold,
					color = if (selected) colors.accent else colors.muted
				)
			}
			Spacer(Modifier.width(10.dp))
			Column(Modifier.weight(1f)) {
				Text(peer.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
				Text(
					"${peer.host}${if (peer.trusted) " · доверено" else ""}",
					fontSize = 11.sp,
					color = colors.muted
				)
			}
			if (selected) Text("✓", fontSize = 16.sp, color = colors.accent)
		}
	}
}

@Composable
private fun TransferCard(progress: TransferProgress, onPause: () -> Unit, onCancel: () -> Unit) {
	val active = progress.state == TransferState.RUNNING ||
		progress.state == TransferState.PAUSED ||
		progress.state == TransferState.WAITING

	Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
		Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				val arrow = if (progress.direction == TransferDirection.SEND) "↑" else "↓"
				Text(
					"$arrow ${progress.peerName}",
					fontSize = 13.sp,
					fontWeight = FontWeight.Medium,
					modifier = Modifier.weight(1f)
				)
				Text(
					stateLabel(progress.state),
					fontSize = 10.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant
				)
			}
			LinearProgressIndicator(
				progress = { progress.fraction },
				modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
				color = LocalKokaColors.current.accent,
				trackColor = LocalKokaColors.current.surfaceAlt
			)
			Row {
				Text(
					"${formatBytes(progress.bytesDone)} / ${formatBytes(progress.bytesTotal)}",
					fontSize = 10.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
					modifier = Modifier.weight(1f)
				)
				Text(
					speedLabel(progress),
					fontSize = 10.sp,
					color = MaterialTheme.colorScheme.onSurfaceVariant
				)
			}
			if (active) {
				Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
					TextButton(onClick = onPause) {
						Text(if (progress.state == TransferState.PAUSED) "Продолжить" else "Пауза", fontSize = 11.sp)
					}
					TextButton(onClick = onCancel) { Text("Отменить", fontSize = 11.sp) }
				}
			}
		}
	}
}

@Composable
private fun SettingsDialog(
	settings: AppSettings,
	onDismiss: () -> Unit,
	onSave: (AppSettings) -> Unit,
	onBattery: () -> Unit
) {
	var name by remember { mutableStateOf(settings.deviceName) }
	var autoAccept by remember { mutableStateOf(settings.autoAcceptTrusted) }
	var boot by remember { mutableStateOf(settings.startOnBoot) }

	AlertDialog(
		onDismissRequest = onDismiss,
		title = { Text("Настройки KokaDrop") },
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
				OutlinedTextField(
					value = name,
					onValueChange = { name = it },
					label = { Text("Имя устройства") },
					singleLine = true
				)
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text("Автоприём с доверенных", fontSize = 12.sp, modifier = Modifier.weight(1f))
					Switch(checked = autoAccept, onCheckedChange = { autoAccept = it })
				}
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text("Запуск после перезагрузки", fontSize = 12.sp, modifier = Modifier.weight(1f))
					Switch(checked = boot, onCheckedChange = { boot = it })
				}
				TextButton(onClick = onBattery) {
					Text("Отключить оптимизацию батареи", fontSize = 11.sp)
				}
			}
		},
		confirmButton = {
			TextButton(onClick = {
				onSave(settings.copy(deviceName = name.trim(), autoAcceptTrusted = autoAccept, startOnBoot = boot))
			}) {
				Text("Сохранить")
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text("Отмена") }
		}
	)
}

private fun requestIgnoreBatteryOptimizations(context: Context) {
	if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
	try {
		val intent = Intent(
			Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
			Uri.parse("package:${context.packageName}")
		)
		context.startActivity(intent)
	} catch (_: Exception) {
		try {
			context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
		} catch (_: Exception) {
		}
	}
}

private fun stateLabel(state: TransferState): String = when (state) {
	TransferState.PREPARING -> "подготовка"
	TransferState.WAITING -> "ожидание"
	TransferState.RUNNING -> "передача"
	TransferState.PAUSED -> "пауза"
	TransferState.DONE -> "готово"
	TransferState.CANCELED -> "отменено"
	TransferState.FAILED -> "ошибка"
}

private fun speedLabel(progress: TransferProgress): String {
	val speed = if (progress.speedBps > 0) "${formatBytes(progress.speedBps)}/с" else "—"
	val eta = when {
		progress.state != TransferState.RUNNING && progress.state != TransferState.PAUSED -> ""
		progress.etaSeconds < 0 -> " · —"
		progress.etaSeconds < 60 -> " · ${progress.etaSeconds} с"
		else -> " · ${progress.etaSeconds / 60} мин"
	}
	return speed + eta
}

private fun formatBytes(bytes: Long): String {
	if (bytes < 1024) return "$bytes Б"
	val kb = bytes / 1024.0
	if (kb < 1024) return String.format(Locale.getDefault(), "%.0f КБ", kb)
	val mb = kb / 1024.0
	if (mb < 1024) return String.format(Locale.getDefault(), "%.1f МБ", mb)
	val gb = mb / 1024.0
	return String.format(Locale.getDefault(), "%.2f ГБ", gb)
}
