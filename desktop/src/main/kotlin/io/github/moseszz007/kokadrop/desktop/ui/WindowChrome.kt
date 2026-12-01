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

/** Заголовок окна: логотип, статус сети, тема, настройки и кнопки окна. */
@Composable
fun KokaTitleBar(
	window: ComposeWindow,
	windowState: WindowState,
	peerCount: Int,
	onToggleTheme: () -> Unit,
	onSettings: () -> Unit,
	onClose: () -> Unit
) {
	val colors = LocalKokaColors.current

	Row(
		Modifier.fillMaxWidth().height(60.dp).padding(start = 16.dp, end = 8.dp),
		verticalAlignment = Alignment.CenterVertically
	) {
		// Слева — область перетаскивания. Кнопки справа лежат вне её,
		// поэтому клики по ним не перехватываются.
		Row(
			Modifier
				.weight(1f)
				.fillMaxHeight()
				.dragWindowByTitleBar(window)
				.toggleMaximizeOnDoubleClick(windowState),
			verticalAlignment = Alignment.CenterVertically
		) {
			LogoBadge(32.dp)
			Spacer(Modifier.width(10.dp))
			Column(Modifier.weight(1f)) {
				TextLine("KokaDrop", size = 15, weight = FontWeight.SemiBold)
				TextLine("локальная сеть", size = 11, color = colors.muted, maxLines = 1)
			}
			StatusPill(peerCount)
			Spacer(Modifier.width(12.dp))
		}

		WindowIconButton(KokaIconType.Theme, onClick = onToggleTheme)
		WindowIconButton(KokaIconType.Settings, onClick = onSettings)
		Spacer(Modifier.width(6.dp))
		WindowIconButton(KokaIconType.Minimize, onClick = { windowState.isMinimized = true })
		WindowIconButton(KokaIconType.Close, danger = true, onClick = onClose)
	}
}

/** Логотип на акцентной плашке. */
@Composable
fun LogoBadge(size: Dp) {
	val colors = LocalKokaColors.current
	Box(
		Modifier
			.size(size)
			.clip(RoundedCornerShape(size / 3f))
			.background(colors.accent),
		contentAlignment = Alignment.Center
	) {
		KokaLogo(size = size * 0.58f, tint = colors.onAccent)
	}
}

@Composable
private fun StatusPill(peerCount: Int) {
	val colors = LocalKokaColors.current
	val online = peerCount > 0
	Row(
		Modifier
			.clip(RoundedCornerShape(50))
			.background(colors.surfaceAlt)
			.padding(horizontal = 10.dp, vertical = 5.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp)
	) {
		Box(
			Modifier.size(6.dp).clip(CircleShape)
				.background(if (online) colors.success else colors.muted)
		)
		TextLine(
			if (online) "$peerCount в сети" else "поиск…",
			size = 11,
			weight = FontWeight.Medium,
			color = if (online) colors.text else colors.muted
		)
	}
}

@Composable
private fun WindowIconButton(icon: KokaIconType, danger: Boolean = false, onClick: () -> Unit) {
	val colors = LocalKokaColors.current
	val interaction = remember { MutableInteractionSource() }
	val hovered by interaction.collectIsHoveredAsState()

	val background by animateColorAsState(
		when {
			hovered && danger -> colors.danger.copy(alpha = 0.12f)
			hovered -> colors.surfaceAlt
			else -> Color.Transparent
		},
		animationSpec = tween(120)
	)
	val contentColor by animateColorAsState(
		when {
			hovered && danger -> colors.danger
			hovered -> colors.text
			else -> colors.muted
		},
		animationSpec = tween(120)
	)

	Box(
		Modifier
			.size(32.dp)
			.clip(RoundedCornerShape(8.dp))
			.background(background)
			.hoverable(interaction)
			.clickable(onClick = onClick),
		contentAlignment = Alignment.Center
	) {
		KokaIcon(type = icon, size = 17.dp, tint = contentColor)
	}
}

/** Тонкая линия-разделитель под заголовком. */
@Composable
fun TitleDivider() {
	Box(Modifier.fillMaxWidth().height(1.dp).background(LocalKokaColors.current.border))
}
