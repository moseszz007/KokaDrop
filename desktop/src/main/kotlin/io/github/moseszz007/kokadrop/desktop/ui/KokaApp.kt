package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowState
import io.github.moseszz007.kokadrop.core.AppSettings
import io.github.moseszz007.kokadrop.core.DiscoveredPeer
import io.github.moseszz007.kokadrop.core.IncomingRequest
import io.github.moseszz007.kokadrop.core.TransferDirection
import io.github.moseszz007.kokadrop.core.TransferProgress
import io.github.moseszz007.kokadrop.core.TransferState
import io.github.moseszz007.kokadrop.core.TrustedPeer
import io.github.moseszz007.kokadrop.desktop.AppViewModel
import java.util.Locale

private val WindowShape = RoundedCornerShape(14.dp)
private val CardShape = RoundedCornerShape(12.dp)

/** Главное окно KokaDrop: спокойные поверхности, один акцент, тонкие границы. */
@Composable
fun KokaApp(model: AppViewModel, window: ComposeWindow, windowState: WindowState, onClose: () -> Unit) {
	val dark by model.darkTheme.collectAsState()
	KokaTheme(dark) {
		val peers by model.device.peers.collectAsState()
		val transfers by model.device.transfers.collectAsState()
		val incoming by model.device.incoming.collectAsState()
		val settings by model.device.settings.collectAsState()
		val dragOver by model.dragOver.collectAsState()
		val notice by model.notice.collectAsState()
		val colors = LocalKokaColors.current

		var showSettings by remember { mutableStateOf(false) }
		val selectedPeer = peers.firstOrNull { it.id == settings.defaultPeerId } ?: peers.firstOrNull()

		Box(Modifier.fillMaxSize()) {
			Box(
				Modifier
					.fillMaxSize()
					.clip(WindowShape)
					.background(colors.background)
					.border(1.dp, colors.border, WindowShape)
			) {
				Column(Modifier.fillMaxSize()) {
					KokaTitleBar(
						window = window,
						windowState = windowState,
						peerCount = peers.size,
						onToggleTheme = { model.toggleTheme() },
						onSettings = { showSettings = true },
						onClose = onClose
					)
					TitleDivider()

					Column(
						Modifier
							.weight(1f)
							.fillMaxWidth()
							.verticalScroll(rememberScrollState())
							.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
						verticalArrangement = Arrangement.spacedBy(18.dp)
					) {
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

						Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
							SectionHeader(
								title = "Устройства рядом",
								trailing = if (peers.isEmpty()) "поиск…" else "${peers.size}",
								actionIcon = KokaIconType.Refresh,
								onAction = { model.device.announceNow() }
							)
							if (peers.isEmpty()) {
								HintCard("Ищем устройства KokaDrop в локальной сети. Проверьте, что оба устройства в одном Wi-Fi.")
							} else {
								peers.forEach { peer ->
									PeerRow(
										peer = peer,
										selected = peer.id == selectedPeer?.id,
										onClick = { model.device.setDefaultPeer(peer.id) }
									)
								}
							}
						}

						Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
							SectionHeader(
								title = "Передачи",
								trailing = if (transfers.isEmpty()) "" else "${transfers.count { it.state == TransferState.RUNNING }} активных",
								actionLabel = "Очистить",
								showAction = transfers.any {
									it.state == TransferState.DONE ||
										it.state == TransferState.CANCELED ||
										it.state == TransferState.FAILED
								},
								onAction = { model.device.clearFinished() }
							)
							if (transfers.isEmpty()) {
								HintCard("Перетащите файл в окно или на плавающую иконку — прогресс появится здесь.")
							} else {
								transfers.forEach { progress ->
									TransferRow(
										progress = progress,
										onPause = { model.device.pauseOrResume(progress.id) },
										onCancel = { model.device.cancel(progress.id) }
									)
								}
							}
						}
					}

					FooterBar()
				}

				notice?.let { text -> Toast(text, Modifier.align(Alignment.BottomCenter)) }

				if (showSettings) {
					SettingsOverlay(
						settings = settings,
						autostart = remember { model.isAutostartEnabled() },
						sendTo = remember { model.isSendToInstalled() },
						trusted = remember { model.device.trustStore.list() },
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
}

/** Пунктирная рамка зоны приёма. */
private fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.dp): Modifier = drawBehind {
	val stroke = Stroke(
		width = width.toPx(),
		pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), 0f)
	)
	drawRoundRect(color = color, cornerRadius = CornerRadius(radius.toPx()), style = stroke)
}

@Composable
private fun DropZone(active: Boolean, peerName: String?, hasPeers: Boolean, onPick: () -> Unit) {
	val colors = LocalKokaColors.current
	val shape = RoundedCornerShape(14.dp)

	Box(
		Modifier
			.fillMaxWidth()
			.heightIn(min = 172.dp)
			.clip(shape)
			.background(if (active) colors.accent.copy(alpha = 0.06f) else colors.surface)
			.then(
				if (active) Modifier.border(1.dp, colors.accent, shape)
				else Modifier.dashedBorder(colors.muted.copy(alpha = 0.38f), 14.dp)
			),
		contentAlignment = Alignment.Center
	) {
		Column(
			Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(10.dp)
		) {
			Box(
				Modifier
					.size(44.dp)
					.clip(CircleShape)
					.background(if (active) colors.accent else colors.surfaceAlt),
				contentAlignment = Alignment.Center
			) {
				KokaIcon(
					type = if (active) KokaIconType.Check else KokaIconType.ArrowDown,
					size = 20.dp,
					tint = if (active) colors.onAccent else colors.accent
				)
			}
			TextLine(
				if (active) "Отпустите файлы" else "Перетащите файлы или папки",
				size = 15,
				weight = FontWeight.Medium
			)
			TextLine(
				if (peerName != null) "Получатель: $peerName" else "Поиск устройств…",
				size = 12,
				color = colors.muted
			)
			Spacer(Modifier.height(2.dp))
			PrimaryButton("Выбрать файлы", enabled = hasPeers, onClick = onPick)
		}
	}
}

@Composable
private fun IncomingCard(request: IncomingRequest, onAccept: (String) -> Unit, onReject: (String) -> Unit) {
	val colors = LocalKokaColors.current
	Column(
		Modifier
			.fillMaxWidth()
			.clip(CardShape)
			.background(colors.accent.copy(alpha = 0.05f))
			.border(1.dp, colors.accent.copy(alpha = 0.30f), CardShape)
			.padding(14.dp),
		verticalArrangement = Arrangement.spacedBy(6.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			TextLine("Входящая передача", size = 13, weight = FontWeight.SemiBold, color = colors.accent)
			Spacer(Modifier.weight(1f))
			TextLine("${request.manifest.files.size} файл(ов)", size = 11, color = colors.muted)
		}
		TextLine("${request.peer.name} · ${formatSize(request.manifest.totalBytes)}", size = 13)
		TextLine("Код сверки: ${request.sas}", size = 11, color = colors.muted)
		Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
			PrimaryButton("Принять", onClick = { onAccept(request.id) })
			GhostButton("Отклонить", onClick = { onReject(request.id) })
		}
	}
}

@Composable
private fun SectionHeader(
	title: String,
	trailing: String,
	actionLabel: String = "",
	actionIcon: KokaIconType? = null,
	showAction: Boolean = true,
	onAction: () -> Unit
) {
	val colors = LocalKokaColors.current
	Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
		TextLine(title, size = 12, weight = FontWeight.SemiBold, color = colors.muted, maxLines = 1)
		if (trailing.isNotEmpty()) {
			Spacer(Modifier.width(8.dp))
			TextLine(trailing, size = 11, color = colors.muted.copy(alpha = 0.7f))
		}
		Spacer(Modifier.weight(1f))
		if (showAction) {
			if (actionIcon != null) {
				IconActionButton(actionIcon, onAction)
			} else if (actionLabel.isNotEmpty()) {
				TextButtonLight(actionLabel, onClick = onAction)
			}
		}
	}
}

@Composable
private fun IconActionButton(icon: KokaIconType, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()
	Box(
		Modifier
			.size(28.dp)
			.clip(RoundedCornerShape(8.dp))
			.background(if (hovered) colors.surfaceAlt else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick),
		contentAlignment = Alignment.Center
	) {
		KokaIcon(icon, size = 16.dp, tint = if (hovered) colors.text else colors.muted)
	}
}

@Composable
private fun PeerRow(peer: DiscoveredPeer, selected: Boolean, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()

	Row(
		Modifier
			.fillMaxWidth()
			.clip(CardShape)
			.background(if (selected) colors.accent.copy(alpha = 0.05f) else colors.surface)
			.border(
				1.dp,
				when {
					selected -> colors.accent.copy(alpha = 0.35f)
					hovered -> colors.borderStrong
					else -> colors.border
				},
				CardShape
			)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(12.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(
			Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(colors.surfaceAlt),
			contentAlignment = Alignment.Center
		) {
			TextLine(
				if (peer.isAndroid) "A" else "W",
				size = 13,
				weight = FontWeight.SemiBold,
				color = if (selected) colors.accent else colors.muted
			)
		}
		Spacer(Modifier.width(11.dp))
		Column(Modifier.weight(1f)) {
			TextLine(peer.name, size = 13, weight = FontWeight.Medium, maxLines = 1, modifier = Modifier.fillMaxWidth())
			TextLine(
				buildString {
					append(peer.host)
					append(" · ")
					append(if (peer.isAndroid) "Android" else "Windows")
					if (peer.trusted) append(" · доверено")
				},
				size = 11,
				color = colors.muted,
				maxLines = 1
			)
		}
		if (selected) {
			Tag("получатель", colors.accent)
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
		Modifier
			.fillMaxWidth()
			.clip(CardShape)
			.background(colors.surface)
			.border(1.dp, colors.border, CardShape)
			.padding(12.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(
				Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceAlt),
				contentAlignment = Alignment.Center
			) {
				KokaIcon(
					type = if (progress.direction == TransferDirection.SEND) KokaIconType.ArrowUp else KokaIconType.ArrowDown,
					size = 14.dp,
					tint = colors.accent
				)
			}
			Spacer(Modifier.width(9.dp))
			TextLine(
				progress.peerName,
				size = 12,
				weight = FontWeight.Medium,
				modifier = Modifier.weight(1f),
				maxLines = 1
			)
			Tag(stateLabel(progress.state), stateColor(progress.state))
		}

		ProgressBar(progress.fraction, active)

		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
			TextLine(
				"${formatSize(progress.bytesDone)} / ${formatSize(progress.bytesTotal)}",
				size = 11,
				color = colors.muted
			)
			Spacer(Modifier.weight(1f))
			TextLine(speedLabel(progress), size = 11, color = colors.muted)
		}

		if (progress.message.isNotEmpty()) {
			TextLine(progress.message, size = 11, color = colors.muted, maxLines = 1, modifier = Modifier.fillMaxWidth())
		}

		if (active) {
			Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				GhostButton(
					if (progress.state == TransferState.PAUSED) "Продолжить" else "Пауза",
					onClick = onPause
				)
				GhostButton("Отмена", onClick = onCancel)
			}
		}
	}
}

@Composable
private fun ProgressBar(fraction: Float, active: Boolean) {
	val colors = LocalKokaColors.current
	val value by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(200))
	Box(
		Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.surfaceAlt)
	) {
		if (value > 0f) {
			Box(
				Modifier
					.fillMaxWidth(value)
					.fillMaxHeight()
					.clip(RoundedCornerShape(2.dp))
					.background(if (active) colors.accent else colors.muted.copy(alpha = 0.45f))
			)
		}
	}
}

@Composable
private fun HintCard(text: String) {
	val colors = LocalKokaColors.current
	Box(
		Modifier
			.fillMaxWidth()
			.clip(CardShape)
			.background(colors.surfaceAlt.copy(alpha = 0.6f))
			.padding(horizontal = 12.dp, vertical = 11.dp)
	) {
		TextLine(text, size = 11, color = colors.muted, maxLines = 3)
	}
}

@Composable
private fun FooterBar() {
	val colors = LocalKokaColors.current
	Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
	Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
		TextLine("Трафик не покидает локальную сеть · KokaDrop 1.0", size = 10, color = colors.muted, maxLines = 1)
	}
}

@Composable
private fun Toast(text: String, modifier: Modifier) {
	val colors = LocalKokaColors.current
	Row(
		modifier
			.padding(14.dp)
			.fillMaxWidth()
			.clip(RoundedCornerShape(10.dp))
			.background(colors.surface)
			.border(1.dp, colors.borderStrong, RoundedCornerShape(10.dp))
			.padding(horizontal = 12.dp, vertical = 10.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(Modifier.size(6.dp).clip(CircleShape).background(colors.accent))
		Spacer(Modifier.width(9.dp))
		TextLine(text, size = 11, maxLines = 2)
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
		Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClick = onDismiss),
		contentAlignment = Alignment.Center
	) {
		Column(
			Modifier
				.fillMaxWidth(0.92f)
				.heightIn(max = 560.dp)
				.clip(RoundedCornerShape(14.dp))
				.background(colors.surface)
				.border(1.dp, colors.borderStrong, RoundedCornerShape(14.dp))
				.clickable(enabled = false) { }
				.verticalScroll(rememberScrollState())
				.padding(18.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp)
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				TextLine("Настройки", size = 15, weight = FontWeight.SemiBold)
				Spacer(Modifier.weight(1f))
				TextButtonLight("закрыть", onClick = onDismiss)
			}

			OutlinedTextField(
				value = name,
				onValueChange = { name = it },
				label = { Text("Имя устройства", fontSize = 11.sp) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth()
			)
			OutlinedTextField(
				value = saveDir,
				onValueChange = { saveDir = it },
				label = { Text("Папка сохранения (пусто = Загрузки\\KokaDrop)", fontSize = 11.sp) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth()
			)

			ToggleRow("Автоприём с доверенных", autoAccept) { autoAccept = it }
			ToggleRow("Плавающая иконка приёма", puck) { puck = it }
			ToggleRow("Запускать при входе в Windows", boot) {
				boot = it
				onAutostart(it)
			}
			ToggleRow("Пункт «Отправить → KokaDrop»", sendToOn) {
				sendToOn = it
				onSendTo(it)
			}

			if (trusted.isNotEmpty()) {
				TextLine("Доверенные устройства", size = 11, weight = FontWeight.SemiBold, color = colors.muted)
				trusted.forEach { peer ->
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						TextLine(peer.name.ifBlank { peer.fingerprint }, size = 11, modifier = Modifier.weight(1f))
						TextButtonLight("забыть") { onForget(peer.fingerprint) }
					}
				}
			}

			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
				GhostButton("Отмена", onClick = onDismiss)
				Spacer(Modifier.width(6.dp))
				PrimaryButton("Сохранить", onClick = {
					onSave(
						settings.copy(
							deviceName = name.trim(),
							autoAcceptTrusted = autoAccept,
							saveDir = saveDir.trim(),
							showPuck = puck
						)
					)
				})
			}
		}
	}
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	val colors = LocalKokaColors.current
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		TextLine(title, size = 12, modifier = Modifier.weight(1f))
		Switch(checked = checked, onCheckedChange = onChange)
	}
	Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	Box(
		Modifier
			.clip(RoundedCornerShape(9.dp))
			.background(if (enabled) colors.accent else colors.surfaceAlt)
			.clickable(enabled = enabled, onClick = onClick)
			.padding(horizontal = 16.dp, vertical = 8.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(
			text,
			size = 12,
			weight = FontWeight.Medium,
			color = if (enabled) colors.onAccent else colors.muted,
			maxLines = 1
		)
	}
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()
	Box(
		Modifier
			.clip(RoundedCornerShape(9.dp))
			.background(if (hovered) colors.surfaceAlt else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(horizontal = 14.dp, vertical = 8.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(text, size = 12, weight = FontWeight.Medium, color = if (hovered) colors.text else colors.muted, maxLines = 1)
	}
}

@Composable
private fun TextButtonLight(text: String, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()
	Box(
		Modifier
			.clip(RoundedCornerShape(7.dp))
			.background(if (hovered) colors.surfaceAlt else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(horizontal = 8.dp, vertical = 5.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(text, size = 11, weight = FontWeight.Medium, color = if (hovered) colors.text else colors.muted, maxLines = 1)
	}
}

@Composable
private fun Tag(text: String, color: Color) {
	Box(
		Modifier
			.clip(RoundedCornerShape(50))
			.background(color.copy(alpha = 0.10f))
			.padding(horizontal = 8.dp, vertical = 3.dp)
	) {
		TextLine(text, size = 10, weight = FontWeight.Medium, color = color, maxLines = 1)
	}
}

@Composable
fun TextLine(
	text: String,
	size: Int = 13,
	weight: FontWeight = FontWeight.Normal,
	color: Color = LocalKokaColors.current.text,
	modifier: Modifier = Modifier,
	maxLines: Int = 2
) {
	Text(
		text = text,
		modifier = modifier,
		color = color,
		fontSize = size.sp,
		fontWeight = weight,
		maxLines = maxLines,
		overflow = TextOverflow.Ellipsis
	)
}

@Composable
private fun stateColor(state: TransferState): Color {
	val colors = LocalKokaColors.current
	return when (state) {
		TransferState.DONE -> colors.success
		TransferState.FAILED, TransferState.CANCELED -> colors.danger
		TransferState.PAUSED -> colors.warning
		TransferState.RUNNING -> colors.accent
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

/**
 * Плавающая иконка-приёмник: полупрозрачная «стеклянная» кнопка без фона окна,
 * чтобы не закрывать рабочий стол.
 */
@Composable
fun PuckView(model: AppViewModel) {
	val dark by model.darkTheme.collectAsState()
	val dragOver by model.dragOver.collectAsState()
	KokaTheme(dark) {
		val colors = LocalKokaColors.current
		val scale by animateFloatAsState(if (dragOver) 1.06f else 1f, animationSpec = tween(120))
		val diameter = 58f * scale

		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			// мягкая тень под «стеклом»
			Box(
				Modifier
					.size(diameter.dp)
					.offset(y = 2.dp)
					.background(Color(0x33000000), CircleShape)
			)
			Box(
				Modifier
					.size(diameter.dp)
					.clip(CircleShape)
					.background(
						if (dragOver) colors.accent.copy(alpha = 0.92f)
						else colors.surface.copy(alpha = 0.72f)
					)
					.border(
						1.dp,
						if (dragOver) Color.Transparent else colors.border.copy(alpha = 0.9f),
						CircleShape
					),
				contentAlignment = Alignment.Center
			) {
				KokaLogo(
					size = (diameter * 0.5f).dp,
					tint = if (dragOver) colors.onAccent else colors.accent
				)
			}
		}
	}
}
