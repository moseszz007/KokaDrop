package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.moseszz007.kokadrop.core.AppSettings
import io.github.moseszz007.kokadrop.core.DiscoveredPeer
import io.github.moseszz007.kokadrop.core.IncomingRequest
import io.github.moseszz007.kokadrop.core.TransferDirection
import io.github.moseszz007.kokadrop.core.TransferProgress
import io.github.moseszz007.kokadrop.core.TransferState
import io.github.moseszz007.kokadrop.core.TrustedPeer
import io.github.moseszz007.kokadrop.desktop.AppViewModel
import java.util.Locale

/** Главный экран KokaDrop для Windows. */
@Composable
fun KokaApp(model: AppViewModel) {
	val dark by model.darkTheme.collectAsState()
	KokaTheme(dark) {
		val peers by model.device.peers.collectAsState()
		val transfers by model.device.transfers.collectAsState()
		val incoming by model.device.incoming.collectAsState()
		val settings by model.device.settings.collectAsState()
		val dragOver by model.dragOver.collectAsState()
		val notice by model.notice.collectAsState()

		var showSettings by remember { mutableStateOf(false) }
		val selectedPeer = peers.firstOrNull { it.id == settings.defaultPeerId } ?: peers.firstOrNull()
		val colors = LocalKokaColors.current

		Box(Modifier.fillMaxSize().background(colors.background)) {
			Column(
				Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp)
			) {
				Header(
					dark = dark,
					onToggleTheme = { model.toggleTheme() },
					onSettings = { showSettings = true }
				)
				DropZone(
					active = dragOver,
					peerName = selectedPeer?.name,
					hasPeers = peers.isNotEmpty(),
					onPick = { model.pickAndSend() }
				)
				incoming.firstOrNull()?.let { request ->
					IncomingCard(
						request = request,
						onAccept = { model.device.respond(it, true) },
						onReject = { model.device.respond(it, false) }
					)
				}
				PeersSection(
					peers = peers,
					defaultPeerId = settings.defaultPeerId,
					onSelect = { id -> model.device.setDefaultPeer(id) },
					onRefresh = { model.device.announceNow() }
				)
				TransfersSection(
					transfers = transfers,
					onPause = { model.device.pauseOrResume(it) },
					onCancel = { model.device.cancel(it) },
					onClear = { model.device.clearFinished() }
				)
				Spacer(Modifier.height(6.dp))
			}

			notice?.let { text ->
				NoticeBar(text, Modifier.align(Alignment.BottomCenter))
			}

			if (showSettings) {
				SettingsOverlay(
					settings = settings,
					autostart = remember { model.isAutostartEnabled() },
					sendTo = remember { model.isSendToInstalled() },
					trusted = remember(showSettings) { model.device.trustStore.list() },
					onDismiss = { showSettings = false },
					onSave = { next -> model.saveSettings { next }; showSettings = false },
					onAutostart = { model.setAutostart(it) },
					onSendTo = { model.setSendTo(it) },
					onForget = { model.device.trustStore.remove(it); showSettings = false }
				)
			}
		}
	}
}

/** Плавающая иконка-приёмник: в неё удобно ронять файлы, не открывая окно. */
@Composable
fun PuckView(model: AppViewModel) {
	val dark by model.darkTheme.collectAsState()
	val dragOver by model.dragOver.collectAsState()
	KokaTheme(dark) {
		val scale by animateFloatAsState(if (dragOver) 1.12f else 1f, animationSpec = tween(140))
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Box(
				Modifier
					.size((66f * scale).dp)
					.clip(CircleShape)
					.background(Brush.linearGradient(listOf(KokaBlue, KokaGreen)))
					.border(2.dp, if (dragOver) Color.White else Color(0x33FFFFFF), CircleShape),
				contentAlignment = Alignment.Center
			) {
				Column(horizontalAlignment = Alignment.CenterHorizontally) {
					Text("K", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
					Text(
						if (dragOver) "сюда" else "KokaDrop",
						color = Color.White,
						fontSize = 8.sp
					)
				}
			}
		}
	}
}

@Composable
private fun Header(dark: Boolean, onToggleTheme: () -> Unit, onSettings: () -> Unit) {
	val colors = LocalKokaColors.current
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Box(
			Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
				.background(Brush.linearGradient(listOf(KokaBlue, KokaGreen))),
			contentAlignment = Alignment.Center
		) {
			Text("K", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
		}
		Spacer(Modifier.width(10.dp))
		Column(Modifier.weight(1f)) {
			Label("KokaDrop", size = 18, weight = FontWeight.SemiBold)
			Label("Быстрая передача по локальной сети", size = 11, color = colors.muted)
		}
		TextButton(onClick = onToggleTheme) {
			Text(if (dark) "☀" else "☾", color = colors.text, fontSize = 16.sp)
		}
		TextButton(onClick = onSettings) {
			Text("⚙", color = colors.text, fontSize = 16.sp)
		}
	}
}

@Composable
private fun DropZone(active: Boolean, peerName: String?, hasPeers: Boolean, onPick: () -> Unit) {
	val colors = LocalKokaColors.current
	val borderColor = if (active) colors.accent2 else colors.border
	Box(
		Modifier
			.fillMaxWidth()
			.height(136.dp)
			.clip(RoundedCornerShape(18.dp))
			.background(if (active) colors.accent2.copy(alpha = 0.12f) else colors.surface)
			.border(if (active) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp)),
		contentAlignment = Alignment.Center
	) {
		Column(
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(8.dp)
		) {
			Label(
				if (active) "Отпустите, чтобы отправить" else "Перетащите файлы или папки сюда",
				size = 14,
				weight = FontWeight.Medium
			)
			Label(
				if (peerName != null) "Получатель: $peerName" else "Поиск устройств KokaDrop…",
				size = 11,
				color = colors.muted
			)
			Button(
				onClick = onPick,
				enabled = hasPeers,
				shape = RoundedCornerShape(10.dp),
				colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
			) {
				Text("Выбрать файлы", fontSize = 12.sp)
			}
		}
	}
}

@Composable
private fun IncomingCard(request: IncomingRequest, onAccept: (String) -> Unit, onReject: (String) -> Unit) {
	val colors = LocalKokaColors.current
	Column(
		Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
			.background(colors.accent.copy(alpha = 0.12f))
			.border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
			.padding(14.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp)
	) {
		Label("Входящая передача", size = 13, weight = FontWeight.SemiBold, color = colors.accent)
		Label("${request.peer.name} · ${request.manifest.files.size} файл(ов) · ${formatSize(request.manifest.totalBytes)}", size = 12)
		Label("Код сверки: ${request.sas}", size = 11, color = colors.muted)
		Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			Button(
				onClick = { onAccept(request.id) },
				shape = RoundedCornerShape(10.dp),
				colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
			) {
				Text("Принять", fontSize = 12.sp)
			}
			TextButton(onClick = { onReject(request.id) }) {
				Text("Отклонить", color = colors.muted, fontSize = 12.sp)
			}
		}
	}
}

@Composable
private fun PeersSection(
	peers: List<DiscoveredPeer>,
	defaultPeerId: String,
	onSelect: (String) -> Unit,
	onRefresh: () -> Unit
) {
	val colors = LocalKokaColors.current
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Label("Устройства рядом", size = 13, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
		TextButton(onClick = onRefresh) {
			Text("⟳", color = colors.muted, fontSize = 14.sp)
		}
	}
	if (peers.isEmpty()) {
		Hint("Пока никого не видно. Проверьте, что оба устройства в одной Wi-Fi сети.")
	} else {
		Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
			peers.forEach { peer ->
				PeerRow(
					peer = peer,
					selected = peer.id == defaultPeerId || (defaultPeerId.isEmpty() && peers.first() == peer),
					onClick = { onSelect(peer.id) }
				)
			}
		}
	}
}

@Composable
private fun PeerRow(peer: DiscoveredPeer, selected: Boolean, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	Row(
		Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(12.dp))
			.background(if (selected) colors.accent.copy(alpha = 0.10f) else colors.surface)
			.clickable(onClick = onClick)
			.padding(10.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(
			Modifier.size(30.dp).clip(CircleShape).background(colors.surfaceAlt),
			contentAlignment = Alignment.Center
		) {
			Text(if (peer.isAndroid) "📱" else "🖥", fontSize = 14.sp)
		}
		Spacer(Modifier.width(10.dp))
		Column(Modifier.weight(1f)) {
			Label(peer.name, size = 13, weight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
			Label(
				buildString {
					append(peer.host)
					append(":")
					append(peer.port)
					if (peer.trusted) append(" · доверено")
				},
				size = 10,
				color = colors.muted
			)
		}
		if (selected) {
			Label("по умолчанию", size = 9, color = colors.accent)
		}
	}
}

@Composable
private fun TransfersSection(
	transfers: List<TransferProgress>,
	onPause: (String) -> Unit,
	onCancel: (String) -> Unit,
	onClear: () -> Unit
) {
	val colors = LocalKokaColors.current
	val hasFinished = transfers.any {
		it.state == TransferState.DONE || it.state == TransferState.CANCELED || it.state == TransferState.FAILED
	}
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Label("Передачи", size = 13, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
		if (hasFinished) {
			TextButton(onClick = onClear) {
				Text("Очистить", color = colors.muted, fontSize = 11.sp)
			}
		}
	}
	if (transfers.isEmpty()) {
		Hint("Здесь появится прогресс: скорость, объём и оставшееся время.")
	} else {
		Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
			transfers.forEach { progress ->
				TransferRow(progress, onPause = { onPause(progress.id) }, onCancel = { onCancel(progress.id) })
			}
		}
	}
}

@Composable
private fun TransferRow(progress: TransferProgress, onPause: () -> Unit, onCancel: () -> Unit) {
	val colors = LocalKokaColors.current
	val active = progress.state == TransferState.RUNNING ||
		progress.state == TransferState.PAUSED ||
		progress.state == TransferState.WAITING

	Column(
		Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(12.dp),
		verticalArrangement = Arrangement.spacedBy(6.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			val arrow = if (progress.direction == TransferDirection.SEND) "↑" else "↓"
			Label("$arrow ${progress.peerName}", size = 12, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
			Label(stateLabel(progress.state), size = 10, color = stateColor(progress.state))
		}
		ProgressBar(progress.fraction, active)
		Row(Modifier.fillMaxWidth()) {
			Label(
				"${formatSize(progress.bytesDone)} / ${formatSize(progress.bytesTotal)}",
				size = 10,
				color = colors.muted
			)
			Spacer(Modifier.weight(1f))
			Label(speedLabel(progress), size = 10, color = colors.muted)
		}
		if (progress.message.isNotEmpty()) {
			Label(progress.message, size = 10, color = colors.muted, modifier = Modifier.fillMaxWidth())
		}
		if (active) {
			Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				TextButton(onClick = onPause) {
					Text(if (progress.state == TransferState.PAUSED) "Продолжить" else "Пауза", fontSize = 11.sp, color = colors.accent)
				}
				TextButton(onClick = onCancel) {
					Text("Отменить", fontSize = 11.sp, color = colors.muted)
				}
			}
		}
	}
}

@Composable
private fun ProgressBar(fraction: Float, active: Boolean) {
	val colors = LocalKokaColors.current
	val value by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(220))
	Box(
		Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.surfaceAlt)
	) {
		Box(
			Modifier
				.fillMaxWidth(value)
				.height(6.dp)
				.clip(RoundedCornerShape(3.dp))
				.background(
					if (active) Brush.horizontalGradient(listOf(KokaBlue, KokaGreen))
					else Brush.horizontalGradient(listOf(colors.muted, colors.muted))
				)
		)
	}
}

@Composable
private fun NoticeBar(text: String, modifier: Modifier) {
	Box(
		modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
			.background(Color(0xF01B2436)).padding(12.dp)
	) {
		Text(text, color = Color(0xFFE8EDF7), fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
	}
}

@Composable
private fun SettingsOverlay(
	settings: AppSettings,
	autostart: Boolean,
	sendTo: Boolean,
	trusted: List<TrustedPeer>,
	onDismiss: () -> Unit,
	onSave: (AppSettings) -> Unit,
	onAutostart: (Boolean) -> Unit,
	onSendTo: (Boolean) -> Unit,
	onForget: (String) -> Unit
) {
	val colors = LocalKokaColors.current
	var name by remember { mutableStateOf(settings.deviceName) }
	var autoAccept by remember { mutableStateOf(settings.autoAcceptTrusted) }
	var saveDir by remember { mutableStateOf(settings.saveDir) }
	var puck by remember { mutableStateOf(settings.showPuck) }
	var boot by remember { mutableStateOf(autostart) }
	var sendToOn by remember { mutableStateOf(sendTo) }

	Box(
		Modifier.fillMaxSize().background(Color(0xB3000000)).clickable(onClick = onDismiss),
		contentAlignment = Alignment.Center
	) {
		Column(
			Modifier
				.fillMaxWidth(0.94f)
				.clip(RoundedCornerShape(18.dp))
				.background(colors.surface)
				.clickable(enabled = false) { }
				.padding(18.dp)
				.verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(10.dp)
		) {
			Label("Настройки", size = 16, weight = FontWeight.SemiBold)
			OutlinedTextField(
				value = name,
				onValueChange = { name = it },
				label = { Text("Имя устройства") },
				singleLine = true,
				modifier = Modifier.fillMaxWidth()
			)
			OutlinedTextField(
				value = saveDir,
				onValueChange = { saveDir = it },
				label = { Text("Папка сохранения (пусто = Загрузки\\KokaDrop)") },
				singleLine = true,
				modifier = Modifier.fillMaxWidth()
			)
			ToggleLine("Автоприём с доверенных устройств", autoAccept) { autoAccept = it }
			ToggleLine("Плавающая иконка приёма", puck) { puck = it }
			ToggleLine("Запускать при входе в Windows", boot) {
				boot = it
				onAutostart(it)
			}
			ToggleLine("Пункт «Отправить → KokaDrop» в Проводнике", sendToOn) {
				sendToOn = it
				onSendTo(it)
			}

			if (trusted.isNotEmpty()) {
				Label("Доверенные устройства", size = 12, weight = FontWeight.SemiBold)
				trusted.forEach { peer ->
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						Label(peer.name.ifBlank { peer.fingerprint }, size = 11, modifier = Modifier.weight(1f))
						TextButton(onClick = { onForget(peer.fingerprint) }) {
							Text("забыть", fontSize = 10.sp, color = colors.muted)
						}
					}
				}
			}

			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
				TextButton(onClick = onDismiss) { Text("Отмена", color = colors.muted, fontSize = 12.sp) }
				Button(
					onClick = {
						onSave(
							settings.copy(
								deviceName = name.trim(),
								autoAcceptTrusted = autoAccept,
								saveDir = saveDir.trim(),
								showPuck = puck
							)
						)
					},
					shape = RoundedCornerShape(10.dp),
					colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
				) {
					Text("Сохранить", fontSize = 12.sp)
				}
			}
		}
	}
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Label(title, size = 12, modifier = Modifier.weight(1f))
		Checkbox(checked = checked, onCheckedChange = onChange)
	}
}

@Composable
private fun Hint(text: String) {
	val colors = LocalKokaColors.current
	Box(
		Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceAlt).padding(12.dp)
	) {
		Label(text, size = 11, color = colors.muted)
	}
}

@Composable
private fun Label(
	text: String,
	size: Int = 13,
	weight: FontWeight = FontWeight.Normal,
	color: Color = LocalKokaColors.current.text,
	modifier: Modifier = Modifier
) {
	Text(
		text = text,
		modifier = modifier,
		color = color,
		fontSize = size.sp,
		fontWeight = weight,
		maxLines = 2,
		overflow = TextOverflow.Ellipsis
	)
}

@Composable
private fun stateColor(state: TransferState): Color {
	val colors = LocalKokaColors.current
	return when (state) {
		TransferState.DONE -> colors.accent2
		TransferState.FAILED, TransferState.CANCELED -> Color(0xFFE0605E)
		TransferState.PAUSED -> Color(0xFFE0A24A)
		else -> colors.muted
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
	val speed = if (progress.speedBps > 0) "${formatSize(progress.speedBps)}/с" else "—"
	val eta = when {
		progress.state != TransferState.RUNNING && progress.state != TransferState.PAUSED -> ""
		progress.etaSeconds < 0 -> " · осталось: —"
		progress.etaSeconds < 60 -> " · ${progress.etaSeconds} с"
		else -> " · ${progress.etaSeconds / 60} мин ${progress.etaSeconds % 60} с"
	}
	return speed + eta
}

internal fun formatSize(bytes: Long): String {
	if (bytes < 1024) return "$bytes Б"
	val kb = bytes / 1024.0
	if (kb < 1024) return String.format(Locale.getDefault(), "%.0f КБ", kb)
	val mb = kb / 1024.0
	if (mb < 1024) return String.format(Locale.getDefault(), "%.1f МБ", mb)
	val gb = mb / 1024.0
	return String.format(Locale.getDefault(), "%.2f ГБ", gb)
}
