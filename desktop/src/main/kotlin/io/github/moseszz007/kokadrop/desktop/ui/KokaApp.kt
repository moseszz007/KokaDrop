package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

private val WindowShape = RoundedCornerShape(18.dp)

/** Главное окно KokaDrop: своя рамка, градиентный фон и «стеклянные» карточки. */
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
					.border(1.dp, Color.White.copy(alpha = if (dark) 0.10f else 0.75f), WindowShape)
			) {
				BackdropGlow()

				Column(Modifier.fillMaxSize()) {
					KokaTitleBar(
						window = window,
						windowState = windowState,
						dark = dark,
						peerCount = peers.size,
						onToggleTheme = { model.toggleTheme() },
						onSettings = { showSettings = true },
						onClose = onClose
					)
					Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))

					Column(
						Modifier
							.weight(1f)
							.fillMaxWidth()
							.verticalScroll(rememberScrollState())
							.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp),
						verticalArrangement = Arrangement.spacedBy(14.dp)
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

						SectionHeader(
							title = "Устройства рядом",
							trailing = if (peers.isEmpty()) "поиск…" else "${peers.size}",
							actionIcon = KokaIconType.Refresh,
							onAction = { model.device.announceNow() }
						)
						if (peers.isEmpty()) {
							HintCard("Ищем устройства KokaDrop в локальной сети. Проверьте, что Windows и телефон в одном Wi-Fi.")
						} else {
							Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
								peers.forEach { peer ->
									PeerRow(
										peer = peer,
										selected = peer.id == selectedPeer?.id,
										onClick = { model.device.setDefaultPeer(peer.id) }
									)
								}
							}
						}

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
							Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
								transfers.forEach { progress ->
									TransferRow(
										progress = progress,
										onPause = { model.device.pauseOrResume(progress.id) },
										onCancel = { model.device.cancel(progress.id) }
									)
								}
							}
						}
						Spacer(Modifier.height(2.dp))
					}

					FooterBar()
				}

				notice?.let { text -> Toast(text, Modifier.align(Alignment.BottomCenter)) }

				if (showSettings) {
					SettingsPanel(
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

/** Цветные «пятна» под содержимым окна. */
@Composable
private fun BoxScope.BackdropGlow() {
	val colors = LocalKokaColors.current
	Box(
		Modifier.align(Alignment.TopStart).offset(x = (-110).dp, y = (-120).dp).size(320.dp)
			.background(Brush.radialGradient(listOf(colors.glowA, Color.Transparent)), CircleShape)
	)
	Box(
		Modifier.align(Alignment.TopEnd).offset(x = 90.dp, y = (-70).dp).size(280.dp)
			.background(Brush.radialGradient(listOf(colors.glowB, Color.Transparent)), CircleShape)
	)
	Box(
		Modifier.align(Alignment.BottomStart).offset(x = (-80).dp, y = 90.dp).size(300.dp)
			.background(Brush.radialGradient(listOf(colors.glowC, Color.Transparent)), CircleShape)
	)
}

@Composable
private fun DropZone(active: Boolean, peerName: String?, hasPeers: Boolean, onPick: () -> Unit) {
	val colors = LocalKokaColors.current
	val transition = rememberInfiniteTransition()
	val pulse by transition.animateFloat(
		initialValue = 0f,
		targetValue = 1f,
		animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart)
	)
	val glow by animateFloatAsState(if (active) 1f else 0.55f, animationSpec = tween(200))
	val borderBrush = Brush.linearGradient(
		listOf(
			colors.accent.copy(alpha = glow),
			colors.accent2.copy(alpha = glow),
			colors.accent3.copy(alpha = glow)
		)
	)

	Box(
		Modifier
			.fillMaxWidth()
			.heightIn(min = 196.dp)
			.clip(RoundedCornerShape(22.dp))
			.background(colors.card)
			.background(
				Brush.linearGradient(
					listOf(
						colors.accent.copy(alpha = if (active) 0.30f else 0.15f),
						colors.accent2.copy(alpha = if (active) 0.22f else 0.09f),
						colors.accent3.copy(alpha = if (active) 0.26f else 0.12f)
					)
				)
			),
		contentAlignment = Alignment.Center
	) {
		Box(
			Modifier.align(Alignment.TopCenter).fillMaxWidth().height(90.dp)
				.background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)))
		)

		Column(
			Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(8.dp)
		) {
			Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
				Box(
					Modifier.size((56 + 24 * pulse).dp).alpha((1f - pulse) * 0.55f)
						.border(1.5.dp, colors.accent, CircleShape)
				)
				Box(
					Modifier.size(56.dp).clip(CircleShape).background(colors.vivid),
					contentAlignment = Alignment.Center
				) {
					KokaIcon(
						type = if (active) KokaIconType.Check else KokaIconType.ArrowDown,
						size = 26.dp,
						tint = Color.White
					)
				}
			}

			TextLine(
				if (active) "Отпустите — отправим" else "Перетащите файлы и папки",
				size = 16,
				weight = FontWeight.SemiBold
			)
			TextLine(
				if (peerName != null) "Получатель: $peerName" else "Ищем устройства в локальной сети…",
				size = 12,
				color = colors.muted
			)
			GradientButton("Выбрать файлы", enabled = hasPeers, onClick = onPick)
		}

		Box(
			Modifier.matchParentSize()
				.border(if (active) 2.dp else 1.dp, borderBrush, RoundedCornerShape(22.dp))
		)
	}
}

@Composable
private fun IncomingCard(request: IncomingRequest, onAccept: (String) -> Unit, onReject: (String) -> Unit) {
	val colors = LocalKokaColors.current
	Column(
		Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(18.dp))
			.background(Brush.horizontalGradient(listOf(colors.accent.copy(alpha = 0.22f), colors.accent2.copy(alpha = 0.16f))))
			.border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
			.padding(14.dp),
		verticalArrangement = Arrangement.spacedBy(6.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			TextLine("Входящая передача", size = 13, weight = FontWeight.Bold, color = colors.accent)
			Spacer(Modifier.weight(1f))
			TextLine("${request.manifest.files.size} файл(ов)", size = 11, color = colors.muted)
		}
		TextLine("${request.peer.name} · ${formatSize(request.manifest.totalBytes)}", size = 13)
		TextLine("Код сверки: ${request.sas}", size = 11, color = colors.muted)
		Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
			GradientButton("Принять", onClick = { onAccept(request.id) })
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
	Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		TextLine(title, size = 13, weight = FontWeight.Bold, color = colors.muted, maxLines = 1)
		if (trailing.isNotEmpty()) {
			Spacer(Modifier.width(8.dp))
			TextLine(trailing, size = 11, color = colors.muted.copy(alpha = 0.85f))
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
			.size(30.dp)
			.clip(RoundedCornerShape(9.dp))
			.background(if (hovered) colors.accent.copy(alpha = 0.14f) else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick),
		contentAlignment = Alignment.Center
	) {
		KokaIcon(icon, size = 17.dp, tint = if (hovered) colors.accent else colors.muted)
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
			.clip(RoundedCornerShape(16.dp))
			.background(
				when {
					selected -> colors.accent.copy(alpha = if (hovered) 0.22f else 0.15f)
					hovered -> colors.cardStrong
					else -> colors.card
				}
			)
			.border(
				1.dp,
				if (selected) colors.accent.copy(alpha = 0.55f) else colors.cardBorder.copy(alpha = if (hovered) 1f else 0.6f),
				RoundedCornerShape(16.dp)
			)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(11.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(
			Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
				.background(if (peer.isAndroid) colors.vivid else Brush.linearGradient(listOf(colors.accent, colors.accent3))),
			contentAlignment = Alignment.Center
		) {
			TextLine(if (peer.isAndroid) "A" else "W", size = 16, color = Color.White, weight = FontWeight.Bold)
		}
		Spacer(Modifier.width(11.dp))
		Column(Modifier.weight(1f)) {
			TextLine(peer.name, size = 14, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.fillMaxWidth())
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
		} else if (hovered) {
			Tag("выбрать", colors.muted)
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
			.clip(RoundedCornerShape(16.dp))
			.background(colors.card)
			.border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
			.padding(13.dp),
		verticalArrangement = Arrangement.spacedBy(8.dp)
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(
				Modifier.size(28.dp).clip(RoundedCornerShape(9.dp))
					.background(
						if (progress.direction == TransferDirection.SEND) colors.brand
						else Brush.linearGradient(listOf(colors.accent3, colors.accent))
					),
				contentAlignment = Alignment.Center
			) {
				KokaIcon(
					type = if (progress.direction == TransferDirection.SEND) KokaIconType.ArrowUp else KokaIconType.ArrowDown,
					size = 15.dp,
					tint = Color.White
				)
			}
			Spacer(Modifier.width(10.dp))
			TextLine(
				progress.peerName,
				size = 13,
				weight = FontWeight.SemiBold,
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
	val value by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(220))
	Box(
		Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
			.background(colors.text.copy(alpha = 0.08f))
	) {
		if (value > 0f) {
			Box(
				Modifier.fillMaxWidth(value).height(8.dp).clip(RoundedCornerShape(4.dp))
					.background(if (active) colors.vivid else SolidColor(colors.muted.copy(alpha = 0.5f)))
			)
		}
	}
}

@Composable
private fun SettingsPanel(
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
		Modifier.fillMaxSize().background(Color(0xB3101827)).clickable(onClick = onDismiss),
		contentAlignment = Alignment.Center
	) {
		Column(
			Modifier
				.fillMaxWidth(0.94f)
				.heightIn(max = 580.dp)
				.clip(RoundedCornerShape(20.dp))
				.background(colors.solid)
				.border(1.dp, colors.cardBorder, RoundedCornerShape(20.dp))
				.clickable(enabled = false) { }
				.verticalScroll(rememberScrollState())
				.padding(18.dp),
			verticalArrangement = Arrangement.spacedBy(10.dp)
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				TextLine("Настройки", size = 16, weight = FontWeight.Bold)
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

			ToggleRow("Автоприём с доверенных устройств", autoAccept) { autoAccept = it }
			ToggleRow("Плавающая иконка приёма", puck) { puck = it }
			ToggleRow("Запускать при входе в Windows", boot) {
				boot = it
				onAutostart(it)
			}
			ToggleRow("Пункт «Отправить → KokaDrop» в Проводнике", sendToOn) {
				sendToOn = it
				onSendTo(it)
			}

			if (trusted.isNotEmpty()) {
				TextLine("Доверенные устройства", size = 11, weight = FontWeight.Bold, color = colors.muted)
				trusted.forEach { peer ->
					Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						TextLine(peer.name.ifBlank { peer.fingerprint }, size = 11, modifier = Modifier.weight(1f))
						TextButtonLight("забыть") { onForget(peer.fingerprint) }
					}
				}
			}

			Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
				GhostButton("Отмена", onClick = onDismiss)
				Spacer(Modifier.width(8.dp))
				GradientButton("Сохранить", onClick = {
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
	Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
}

@Composable
private fun HintCard(text: String) {
	val colors = LocalKokaColors.current
	Box(
		Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
			.background(colors.card)
			.border(1.dp, colors.cardBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
			.padding(14.dp)
	) {
		TextLine(text, size = 12, color = colors.muted, maxLines = 3)
	}
}

@Composable
private fun Toast(text: String, modifier: Modifier) {
	val colors = LocalKokaColors.current
	Row(
		modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
			.background(Color(0xF0101827))
			.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
			.padding(horizontal = 14.dp, vertical = 11.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(Modifier.size(8.dp).clip(CircleShape).background(colors.accent3))
		Spacer(Modifier.width(10.dp))
		TextLine(text, size = 11, color = Color(0xFFEAF0FF), maxLines = 2)
	}
}

@Composable
fun GradientButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val shape = RoundedCornerShape(12.dp)
	Box(
		Modifier
			.clip(shape)
			.background(if (enabled) colors.brand else SolidColor(colors.cardStrong))
			.border(1.dp, if (enabled) Color.Transparent else colors.cardBorder.copy(alpha = 0.8f), shape)
			.clickable(enabled = enabled, onClick = onClick)
			.padding(horizontal = 18.dp, vertical = 9.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(text, size = 13, weight = FontWeight.SemiBold, color = if (enabled) colors.onAccent else colors.muted, maxLines = 1)
	}
}

@Composable
private fun FooterBar() {
	val colors = LocalKokaColors.current
	Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
	Row(
		Modifier.fillMaxWidth().padding(vertical = 9.dp),
		horizontalArrangement = Arrangement.Center,
		verticalAlignment = Alignment.CenterVertically
	) {
		Box(Modifier.size(6.dp).clip(CircleShape).background(colors.success))
		Spacer(Modifier.width(7.dp))
		TextLine("Трафик не покидает локальную сеть · KokaDrop 1.0", size = 10, color = colors.muted, maxLines = 1)
	}
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()
	Box(
		Modifier
			.clip(RoundedCornerShape(11.dp))
			.background(if (hovered) colors.text.copy(alpha = 0.08f) else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(horizontal = 14.dp, vertical = 8.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(text, size = 12, weight = FontWeight.Medium, color = colors.muted, maxLines = 1)
	}
}

@Composable
private fun TextButtonLight(text: String, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()
	Box(
		Modifier
			.clip(RoundedCornerShape(9.dp))
			.background(if (hovered) colors.accent.copy(alpha = 0.12f) else Color.Transparent)
			.hoverable(interaction)
			.clickable(onClick = onClick)
			.padding(horizontal = 9.dp, vertical = 5.dp),
		contentAlignment = Alignment.Center
	) {
		TextLine(text, size = 11, weight = FontWeight.SemiBold, color = colors.accent, maxLines = 1)
	}
}

@Composable
private fun Tag(text: String, color: Color) {
	Box(
		Modifier.clip(RoundedCornerShape(50))
			.background(color.copy(alpha = 0.14f))
			.padding(horizontal = 9.dp, vertical = 3.dp)
	) {
		TextLine(text, size = 10, weight = FontWeight.SemiBold, color = color, maxLines = 1)
	}
}

@Composable
fun TextLine(
	text: String,
	size: Int = 13,
	weight: FontWeight = FontWeight.Normal,
	color: Color = LocalKokaColors.current.text,
	modifier: Modifier = Modifier,
	maxLines: Int = 2,
	align: TextAlign? = null
) {
	Text(
		text = text,
		modifier = modifier,
		color = color,
		fontSize = size.sp,
		fontWeight = weight,
		maxLines = maxLines,
		overflow = TextOverflow.Ellipsis,
		textAlign = align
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

/** Плавающая иконка-приёмник (Puck) в едином стиле. */
@Composable
fun PuckView(model: AppViewModel) {
	val dark by model.darkTheme.collectAsState()
	val dragOver by model.dragOver.collectAsState()
	KokaTheme(dark) {
		val colors = LocalKokaColors.current
		val scale by animateFloatAsState(if (dragOver) 1.10f else 1f, animationSpec = tween(140))
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Box(
				Modifier.size((64f * scale).dp).clip(CircleShape)
					.background(colors.vivid)
					.border(2.dp, Color.White.copy(alpha = if (dragOver) 0.95f else 0.45f), CircleShape),
				contentAlignment = Alignment.Center
			) {
				Column(horizontalAlignment = Alignment.CenterHorizontally) {
					TextLine("K", size = 21, color = Color.White, weight = FontWeight.Bold)
					TextLine(if (dragOver) "сюда" else "KokaDrop", size = 8, color = Color.White, maxLines = 1)
				}
			}
		}
	}
}
