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

/** Фирменные цвета KokaDrop. */
val KokaBlue = Color(0xFF4F7CFF)
val KokaViolet = Color(0xFF8B5CF6)
val KokaCyan = Color(0xFF22D3EE)
val KokaMint = Color(0xFF2DD4A7)

/**
 * Палитра окна. Отдельные роли для «стекла» (полупрозрачные карточки поверх
 * градиентного фона) и для плотных поверхностей внутри карточек.
 */
data class KokaColors(
	val backgroundTop: Color,
	val backgroundBottom: Color,
	val glowA: Color,
	val glowB: Color,
	val glowC: Color,
	val card: Color,
	val cardStrong: Color,
	val cardBorder: Color,
	val solid: Color,
	val text: Color,
	val muted: Color,
	val accent: Color,
	val accent2: Color,
	val accent3: Color,
	val onAccent: Color,
	val success: Color,
	val danger: Color,
	val warning: Color,
	val divider: Color
) {
	val brand: Brush get() = Brush.linearGradient(listOf(accent, accent2))
	val vivid: Brush get() = Brush.linearGradient(listOf(accent, accent2, accent3))
	val background: Brush get() = Brush.verticalGradient(listOf(backgroundTop, backgroundBottom))
}

private fun lightColors() = KokaColors(
	backgroundTop = Color(0xFFF4F7FF),
	backgroundBottom = Color(0xFFE8F1FF),
	glowA = Color(0x8892B8FF),
	glowB = Color(0x77C9A7FF),
	glowC = Color(0x7A8FF3E4),
	card = Color(0xB3FFFFFF),
	cardStrong = Color(0xE6FFFFFF),
	cardBorder = Color(0xFFFFFFFF),
	solid = Color(0xFFFFFFFF),
	text = Color(0xFF0F1729),
	muted = Color(0xFF66748F),
	accent = KokaBlue,
	accent2 = KokaViolet,
	accent3 = KokaCyan,
	onAccent = Color.White,
	success = Color(0xFF12B981),
	danger = Color(0xFFF43F5E),
	warning = Color(0xFFF59E0B),
	divider = Color(0x14000000)
)

private fun darkColors() = KokaColors(
	backgroundTop = Color(0xFF0A1024),
	backgroundBottom = Color(0xFF121A34),
	glowA = Color(0x803A63FF),
	glowB = Color(0x70903EFF),
	glowC = Color(0x6614C8BE),
	card = Color(0x14FFFFFF),
	cardStrong = Color(0x1FFFFFFF),
	cardBorder = Color(0x26FFFFFF),
	solid = Color(0xFF161F36),
	text = Color(0xFFEDF2FF),
	muted = Color(0xFF94A5C6),
	accent = Color(0xFF6E8DFF),
	accent2 = Color(0xFFA78BFA),
	accent3 = Color(0xFF35DAD1),
	onAccent = Color(0xFF0A1024),
	success = Color(0xFF34D399),
	danger = Color(0xFFFB7185),
	warning = Color(0xFFFBBF24),
	divider = Color(0x1AFFFFFF)
)

val LocalKokaColors = staticCompositionLocalOf { lightColors() }

/** Типографика KokaDrop: один системный шрифт на все стили Material. */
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
			secondary = colors.accent2,
			background = colors.backgroundTop,
			surface = colors.solid,
			onSurface = colors.text
		)
	} else {
		lightColorScheme(
			primary = colors.accent,
			secondary = colors.accent2,
			background = colors.backgroundTop,
			surface = colors.solid,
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
