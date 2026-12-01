package io.github.moseszz007.kokadrop.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Логотип KokaDrop: две встречные стрелки — обмен файлами.
 * Тот же знак, что и в Windows-клиенте, нарисован теми же примитивами.
 */
@Composable
fun KokaLogo(size: Dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
	Canvas(modifier.size(size)) {
		val s = this.size.minDimension
		val stroke = s * 0.115f
		val cap = StrokeCap.Round

		// Верхняя стрелка — вправо.
		drawLine(tint, Offset(0.18f * s, 0.33f * s), Offset(0.74f * s, 0.33f * s), stroke, cap)
		drawLine(tint, Offset(0.60f * s, 0.19f * s), Offset(0.78f * s, 0.33f * s), stroke, cap)
		drawLine(tint, Offset(0.60f * s, 0.47f * s), Offset(0.78f * s, 0.33f * s), stroke, cap)

		// Нижняя стрелка — влево.
		drawLine(tint, Offset(0.82f * s, 0.67f * s), Offset(0.26f * s, 0.67f * s), stroke, cap)
		drawLine(tint, Offset(0.40f * s, 0.53f * s), Offset(0.22f * s, 0.67f * s), stroke, cap)
		drawLine(tint, Offset(0.40f * s, 0.81f * s), Offset(0.22f * s, 0.67f * s), stroke, cap)
	}
}
