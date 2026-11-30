package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val KokaBlue = Color(0xFF3D7BFF)
val KokaGreen = Color(0xFF24C6A8)

/** Палитра KokaDrop: светлая и тёмная темы. */
data class KokaColors(
	val background: Color,
	val surface: Color,
	val surfaceAlt: Color,
	val text: Color,
	val muted: Color,
	val border: Color,
	val accent: Color,
	val accent2: Color,
	val onAccent: Color
)

private fun lightColors() = KokaColors(
	background = Color(0xFFF5F7FC),
	surface = Color(0xFFFFFFFF),
	surfaceAlt = Color(0xFFEDF1F9),
	text = Color(0xFF131A28),
	muted = Color(0xFF5B6980),
	border = Color(0xFFD8E0EF),
	accent = KokaBlue,
	accent2 = KokaGreen,
	onAccent = Color.White
)

private fun darkColors() = KokaColors(
	background = Color(0xFF0E1320),
	surface = Color(0xFF161C2B),
	surfaceAlt = Color(0xFF1E2637),
	text = Color(0xFFE8EDF7),
	muted = Color(0xFF95A2BA),
	border = Color(0xFF2A3450),
	accent = KokaBlue,
	accent2 = KokaGreen,
	onAccent = Color.White
)

val LocalKokaColors = staticCompositionLocalOf { lightColors() }

@Composable
fun KokaTheme(dark: Boolean, content: @Composable () -> Unit) {
	val colors = remember(dark) { if (dark) darkColors() else lightColors() }
	val scheme = if (dark) {
		darkColorScheme(
			primary = colors.accent,
			background = colors.background,
			surface = colors.surface,
			onSurface = colors.text
		)
	} else {
		lightColorScheme(
			primary = colors.accent,
			background = colors.background,
			surface = colors.surface,
			onSurface = colors.text
		)
	}
	MaterialTheme(colorScheme = scheme) {
		CompositionLocalProvider(LocalKokaColors provides colors) {
			content()
		}
	}
}
