package io.github.moseszz007.kokadrop.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KokaBlue = Color(0xFF3D7BFF)
val KokaGreen = Color(0xFF24C6A8)

private val DarkScheme = darkColorScheme(
	primary = KokaBlue,
	secondary = KokaGreen,
	background = Color(0xFF0E1320),
	surface = Color(0xFF161C2B),
	onSurface = Color(0xFFE8EDF7)
)

private val LightScheme = lightColorScheme(
	primary = KokaBlue,
	secondary = KokaGreen,
	background = Color(0xFFF5F7FC),
	surface = Color(0xFFFFFFFF),
	onSurface = Color(0xFF131A28)
)

@Composable
fun KokaAndroidTheme(content: @Composable () -> Unit) {
	val dark = isSystemInDarkTheme()
	MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}
