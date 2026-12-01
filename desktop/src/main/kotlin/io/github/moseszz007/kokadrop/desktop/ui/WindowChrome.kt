package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.MouseInfo
import java.awt.Point

/**
 * Перетаскивание окна за заголовок.
 *
 * Compose Desktop не даёт публичного модификатора для этого при
 * `WindowDecoration.Undecorated`, поэтому двигаем окно по абсолютной позиции
 * курсора: так оно не «дрожит», даже когда само уезжает из-под мыши.
 */
fun Modifier.dragWindowByTitleBar(window: ComposeWindow): Modifier = pointerInput(window) {
	var startPointer = Point(0, 0)
	var startLocation = Point(0, 0)
	detectDragGestures(
		onDragStart = {
			val pointer = MouseInfo.getPointerInfo()?.location
			if (pointer != null) {
				startPointer = pointer
				startLocation = window.location
			}
		},
		onDrag = { change, _ ->
			change.consume()
			val pointer = MouseInfo.getPointerInfo()?.location ?: return@detectDragGestures
			window.location = Point(
				startLocation.x + (pointer.x - startPointer.x),
				startLocation.y + (pointer.y - startPointer.y)
			)
		}
	)
}

/** Двойной клик по заголовку — развернуть/восстановить окно. */
fun Modifier.toggleMaximizeOnDoubleClick(windowState: WindowState): Modifier = pointerInput(windowState) {
	detectTapGestures(
		onDoubleTap = {
			windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
				WindowPlacement.Floating
			} else {
				WindowPlacement.Maximized
			}
		}
	)
}

/**
 * Заголовок окна в стиле приложения: логотип, статус сети, тема, настройки и
 * кнопки окна. Слева и по центру — область перетаскивания.
 */
@Composable
fun KokaTitleBar(
	window: ComposeWindow,
	windowState: WindowState,
	dark: Boolean,
	peerCount: Int,
	onToggleTheme: () -> Unit,
	onSettings: () -> Unit,
	onClose: () -> Unit
) {
	val colors = LocalKokaColors.current

	Row(
		Modifier.fillMaxWidth().height(62.dp).padding(start = 18.dp, end = 10.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		// Слева — область перетаскивания окна. Кнопки справа лежат вне её,
		// поэтому клики по ним не перехватываются.
		Row(
			Modifier
				.weight(1f)
				.fillMaxHeight()
				.dragWindowByTitleBar(window)
				.toggleMaximizeOnDoubleClick(windowState),
			verticalAlignment = Alignment.CenterVertically
		) {
			LogoBadge(38.dp)
			Spacer(Modifier.width(11.dp))
			Column(Modifier.weight(1f)) {
				TextLine("KokaDrop", size = 16, weight = FontWeight.Bold)
				TextLine("локальная сеть", size = 11, color = colors.muted, maxLines = 1)
			}
			StatusPill(peerCount)
			Spacer(Modifier.width(12.dp))
		}

		WindowIconButton(icon = KokaIconType.Theme, dark = dark, onClick = onToggleTheme)
		WindowIconButton(icon = KokaIconType.Settings, dark = dark, onClick = onSettings)
		Spacer(Modifier.width(4.dp))
		Box(Modifier.width(1.dp).height(22.dp).background(colors.divider))
		Spacer(Modifier.width(4.dp))
		WindowIconButton(icon = KokaIconType.Minimize, dark = dark, onClick = { windowState.isMinimized = true })
		WindowIconButton(icon = KokaIconType.Close, dark = dark, danger = true, onClick = onClose)
	}
}

@Composable
fun LogoBadge(size: Dp) {
	val colors = LocalKokaColors.current
	Box(
		Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(colors.vivid),
		contentAlignment = Alignment.Center
	) {
		TextLine("K", size = (size.value * 0.52f).toInt(), weight = FontWeight.Bold, color = Color.White)
	}
}

@Composable
private fun StatusPill(peerCount: Int) {
	val colors = LocalKokaColors.current
	val online = peerCount > 0
	Row(
		Modifier
			.clip(RoundedCornerShape(50))
			.background(if (online) colors.success.copy(alpha = 0.14f) else colors.muted.copy(alpha = 0.12f))
			.padding(horizontal = 11.dp, vertical = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(7.dp)
	) {
		Box(
			Modifier.size(8.dp).clip(CircleShape)
				.background(if (online) colors.success else colors.muted)
		)
		TextLine(
			if (online) "$peerCount в сети" else "поиск…",
			size = 11,
			weight = FontWeight.Medium,
			color = if (online) colors.success else colors.muted
		)
	}
}

@Composable
private fun WindowIconButton(icon: KokaIconType, dark: Boolean, danger: Boolean = false, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()

	val background by animateColorAsState(
		when {
			hovered && danger -> colors.danger.copy(alpha = 0.16f)
			hovered -> Color.White.copy(alpha = if (dark) 0.10f else 0.85f)
			else -> Color.Transparent
		},
		animationSpec = tween(140)
	)
	val contentColor by animateColorAsState(
		when {
			hovered && danger -> colors.danger
			hovered -> colors.text
			else -> colors.muted
		},
		animationSpec = tween(140)
	)

	Box(
		Modifier
			.size(34.dp)
			.clip(RoundedCornerShape(10.dp))
			.background(background)
			.hoverable(interaction)
			.clickable(onClick = onClick),
		contentAlignment = Alignment.Center
	) {
		KokaIcon(type = icon, size = 18.dp, tint = contentColor)
	}
}
