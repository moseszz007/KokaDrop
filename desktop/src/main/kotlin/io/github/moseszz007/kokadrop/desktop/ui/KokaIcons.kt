package io.github.moseszz007.kokadrop.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Иконки KokaDrop рисуются на Canvas, а не берутся из системного шрифта:
 * они остаются чёткими на любом DPI и одинаково выглядят на всех машинах.
 */
enum class KokaIconType {
	Close,
	Minimize,
	Settings,
	Theme,
	Refresh,
	ArrowDown,
	ArrowUp,
	Check,
	Pause,
	Play
}

@Composable
fun KokaIcon(
	type: KokaIconType,
	size: Dp = 18.dp,
	tint: Color = LocalKokaColors.current.text,
	modifier: Modifier = Modifier
) {
	Canvas(modifier.size(size)) {
		val s = this.size.minDimension
		val stroke = s * 0.10f
		val line = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)

		fun p(x: Float, y: Float) = Offset(x * s, y * s)

		when (type) {
			KokaIconType.Close -> {
				drawLine(tint, p(0.30f, 0.30f), p(0.70f, 0.70f), stroke, StrokeCap.Round)
				drawLine(tint, p(0.70f, 0.30f), p(0.30f, 0.70f), stroke, StrokeCap.Round)
			}

			KokaIconType.Minimize -> {
				drawLine(tint, p(0.26f, 0.5f), p(0.74f, 0.5f), stroke, StrokeCap.Round)
			}

			KokaIconType.Settings -> {
				val ys = floatArrayOf(0.30f, 0.50f, 0.70f)
				val xs = floatArrayOf(0.38f, 0.62f, 0.44f)
				for (i in 0..2) {
					drawLine(tint, p(0.20f, ys[i]), p(0.80f, ys[i]), stroke * 0.8f, StrokeCap.Round)
					drawCircle(tint, radius = s * 0.085f, center = p(xs[i], ys[i]))
				}
			}

			KokaIconType.Theme -> {
				val radius = s * 0.32f
				drawCircle(tint, radius = radius, center = Offset(s / 2f, s / 2f), style = line)
				drawArc(
					color = tint,
					startAngle = 90f,
					sweepAngle = 180f,
					useCenter = true,
					topLeft = Offset(s / 2f - radius, s / 2f - radius),
					size = Size(radius * 2f, radius * 2f)
				)
			}

			KokaIconType.Refresh -> drawRefresh(tint, s, stroke)
			KokaIconType.ArrowDown -> drawArrow(tint, s, stroke, down = true)
			KokaIconType.ArrowUp -> drawArrow(tint, s, stroke, down = false)

			KokaIconType.Check -> {
				val path = Path().apply {
					moveTo(0.24f * s, 0.52f * s)
					lineTo(0.43f * s, 0.71f * s)
					lineTo(0.77f * s, 0.31f * s)
				}
				drawPath(path, tint, style = line)
			}

			KokaIconType.Pause -> {
				val barWidth = s * 0.13f
				drawRoundBar(tint, s * 0.34f, s * 0.30f, barWidth, s * 0.40f)
				drawRoundBar(tint, s * 0.53f, s * 0.30f, barWidth, s * 0.40f)
			}

			KokaIconType.Play -> {
				val path = Path().apply {
					moveTo(0.36f * s, 0.26f * s)
					lineTo(0.74f * s, 0.50f * s)
					lineTo(0.36f * s, 0.74f * s)
					close()
				}
				drawPath(path, tint)
			}
		}
	}
}

private fun DrawScope.drawRoundBar(color: Color, x: Float, y: Float, width: Float, height: Float) {
	drawRoundRect(
		color = color,
		topLeft = Offset(x, y),
		size = Size(width, height),
		cornerRadius = androidx.compose.ui.geometry.CornerRadius(width / 2f)
	)
}

private fun DrawScope.drawArrow(tint: Color, s: Float, stroke: Float, down: Boolean) {
	val top = if (down) 0.22f else 0.78f
	val bottom = if (down) 0.78f else 0.22f
	drawLine(tint, Offset(s / 2f, top * s), Offset(s / 2f, bottom * s), stroke, StrokeCap.Round)

	val headY = if (down) 0.56f else 0.44f
	val tipY = if (down) 0.78f else 0.22f
	drawLine(tint, Offset(0.28f * s, headY * s), Offset(0.5f * s, tipY * s), stroke, StrokeCap.Round)
	drawLine(tint, Offset(0.72f * s, headY * s), Offset(0.5f * s, tipY * s), stroke, StrokeCap.Round)
}

private fun DrawScope.drawRefresh(tint: Color, s: Float, stroke: Float) {
	val center = s / 2f
	val radius = s * 0.30f
	val startAngle = 60f
	val sweep = 270f

	drawArc(
		color = tint,
		startAngle = startAngle,
		sweepAngle = sweep,
		useCenter = false,
		topLeft = Offset(center - radius, center - radius),
		size = Size(radius * 2f, radius * 2f),
		style = Stroke(width = stroke, cap = StrokeCap.Round)
	)

	// Наконечник стрелки на конце дуги.
	val end = (startAngle + sweep) * PI / 180.0
	val ex = center + radius * cos(end).toFloat()
	val ey = center + radius * sin(end).toFloat()
	val tx = -sin(end).toFloat()
	val ty = cos(end).toFloat()
	val head = s * 0.15f
	val nx = -ty
	val ny = tx

	val path = Path().apply {
		moveTo(ex + tx * head, ey + ty * head)
		lineTo(ex - nx * head * 0.75f, ey - ny * head * 0.75f)
		lineTo(ex + nx * head * 0.75f, ey + ny * head * 0.75f)
		close()
	}
	drawPath(path, tint)
}

/**
 * Логотип KokaDrop: два встречных потока — обмен файлами между устройствами.
 * Рисуется теми же примитивами, что и иконки, и масштабируется без потерь.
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
