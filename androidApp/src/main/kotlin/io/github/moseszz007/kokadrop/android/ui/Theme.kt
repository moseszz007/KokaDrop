package io.github.moseszz007.kokadrop.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Единственный акцент приложения — тот же, что на Windows. */
val KokaAccent = Color(0xFF4F7CFF)

/** Та же сдержанная палитра, что в Windows-клиенте. */
data class KokaColors(
	val background: Color,
	val surface: Color,
	val surfaceAlt: Color,
	val border: Color,
	val text: Color,
	val muted: Color,
	val accent: Color,
	val onAccent: Color,
	val success: Color,
	val danger: Color,
	val warning: Color
)

private fun lightColors() = KokaColors(
	background = Color(0xFFF6F7FA),
	surface = Color(0xFFFFFFFF),
	surfaceAlt = Color(0xFFF0F2F6),
	border = Color(0xFFE6E9F0),
	text = Color(0xFF14181F),
	muted = Color(0xFF6C7686),
	accent = KokaAccent,
	onAccent = Color.White,
	success = Color(0xFF16A34A),
	danger = Color(0xFFE5484D),
	warning = Color(0xFFD97706)
)

private fun darkColors() = KokaColors(
	background = Color(0xFF0E1014),
	surface = Color(0xFF16181E),
	surfaceAlt = Color(0xFF1C1F27),
	border = Color(0xFF262A33),
	text = Color(0xFFE8EAEF),
	muted = Color(0xFF8A93A3),
	accent = Color(0xFF6E8DFF),
	onAccent = Color(0xFF0E1014),
	success = Color(0xFF3DD68C),
	danger = Color(0xFFF2555A),
	warning = Color(0xFFE0A24A)
)

val LocalKokaColors = staticCompositionLocalOf { lightColors() }

@Composable
fun KokaAndroidTheme(content: @Composable () -> Unit) {
	val dark = isSystemInDarkTheme()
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
