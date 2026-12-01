package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

/** Единственный акцент приложения. */
val KokaBlue = Color(0xFF4F7CFF)

/**
 * Сдержанная палитра: почти нейтральный фон, один акцент и семантические цвета.
 * Никаких тройных градиентов — только спокойные поверхности и тонкие границы.
 */
data class KokaColors(
	val backgroundTop: Color,
	val backgroundBottom: Color,
	val surface: Color,
	val surfaceAlt: Color,
	val border: Color,
	val borderStrong: Color,
	val text: Color,
	val muted: Color,
	val accent: Color,
	val onAccent: Color,
	val success: Color,
	val danger: Color,
	val warning: Color
) {
	val background: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))
}

private fun lightColors() = KokaColors(
	backgroundTop = Color(0xFFFCFDFE),
	backgroundBottom = Color(0xFFF3F5F9),
	surface = Color(0xFFFFFFFF),
	surfaceAlt = Color(0xFFF3F5F9),
	border = Color(0xFFE6E9F0),
	borderStrong = Color(0xFFD5DBE7),
	text = Color(0xFF14181F),
	muted = Color(0xFF6C7686),
	accent = KokaBlue,
	onAccent = Color.White,
	success = Color(0xFF16A34A),
	danger = Color(0xFFE5484D),
	warning = Color(0xFFD97706)
)

private fun darkColors() = KokaColors(
	backgroundTop = Color(0xFF121419),
	backgroundBottom = Color(0xFF0E1014),
	surface = Color(0xFF16181E),
	surfaceAlt = Color(0xFF1C1F27),
	border = Color(0xFF262A33),
	borderStrong = Color(0xFF333845),
	text = Color(0xFFE8EAEF),
	muted = Color(0xFF8A93A3),
	accent = Color(0xFF6E8DFF),
	onAccent = Color(0xFF0E1014),
	success = Color(0xFF3DD68C),
	danger = Color(0xFFF2555A),
	warning = Color(0xFFE0A24A)
)

val LocalKokaColors = staticCompositionLocalOf { lightColors() }

/** Типографика KokaDrop: один встроенный шрифт на все стили Material. */
private val KokaTypography: Typography = run {
	val family = KokaFonts.family
	val base = Typography()
	Typography(
		displayLarge = base.displayLarge.copy(fontFamily = family),
		displayMedium = base.displayMedium.copy(fontFamily = family),
		displaySmall = base.displaySmall.copy(fontFamily = family),
		headlineLarge = base.headlineLarge.copy(fontFamily = family),
		headlineMedium = base.headlineMedium.copy(fontFamily = family),
		headlineSmall = base.headlineSmall.copy(fontFamily = family),
		titleLarge = base.titleLarge.copy(fontFamily = family),
		titleMedium = base.titleMedium.copy(fontFamily = family),
		titleSmall = base.titleSmall.copy(fontFamily = family),
		bodyLarge = base.bodyLarge.copy(fontFamily = family),
		bodyMedium = base.bodyMedium.copy(fontFamily = family),
		bodySmall = base.bodySmall.copy(fontFamily = family),
		labelLarge = base.labelLarge.copy(fontFamily = family),
		labelMedium = base.labelMedium.copy(fontFamily = family),
		labelSmall = base.labelSmall.copy(fontFamily = family)
	)
}

@Composable
fun KokaTheme(dark: Boolean, content: @Composable () -> Unit) {
	val colors = remember(dark) { if (dark) darkColors() else lightColors() }
	val scheme = if (dark) {
		darkColorScheme(
			primary = colors.accent,
			secondary = colors.accent,
			background = colors.backgroundTop,
			surface = colors.surface,
			onSurface = colors.text
		)
	} else {
		lightColorScheme(
			primary = colors.accent,
			secondary = colors.accent,
			background = colors.backgroundTop,
			surface = colors.surface,
			onSurface = colors.text
		)
	}
	MaterialTheme(colorScheme = scheme, typography = KokaTypography) {
		CompositionLocalProvider(LocalKokaColors provides colors) {
			ProvideTextStyle(TextStyle(fontFamily = KokaFonts.family, color = colors.text)) {
				content()
			}
		}
	}
}
