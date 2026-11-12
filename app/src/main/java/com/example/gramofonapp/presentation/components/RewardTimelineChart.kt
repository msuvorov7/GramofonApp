package com.example.gramofonapp.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gramofonapp.domain.telemetry.RewardPoint
import kotlin.math.max

/**
 * График сходимости агента: кривая наград по хронологии сессии.
 * Ось Y фиксирована в [-1, 1] — диапазон RewardPolicy, поэтому график
 * стабилен между сессиями и его можно сравнивать визуально.
 *
 * - зеленая/красная заливка — область между кривой и нулем;
 * - пунктирная линия — скользящее среднее (тренд сходимости).
 */
@Composable
fun RewardTimelineChart(
    points: List<RewardPoint>,
    modifier: Modifier = Modifier,
    movingAverageWindow: Int = 5,
) {
    val positiveColor = Color(0xFF43A047)
    val negativeColor = Color(0xFFE53935)
    val maColor = MaterialTheme.colorScheme.primary
    val curveColor = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()

    if (points.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "Нет reward-событий",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val ma = remember(points, movingAverageWindow) { points.movingAverage(movingAverageWindow) }

    Canvas(modifier) {
        val padLeft = 34.dp.toPx()
        val padRight = 12.dp.toPx()
        val padTop = 12.dp.toPx()
        val padBottom = 12.dp.toPx()
        val chartWidth = max(1f, size.width - padLeft - padRight)
        val chartHeight = max(1f, size.height - padTop - padBottom)

        val minTs = points.first().timestamp
        val tsSpan = max(1L, points.last().timestamp - minTs)

        fun xPos(ts: Long): Float = padLeft + (ts - minTs).toFloat() / tsSpan * chartWidth
        fun yPos(reward: Float): Float = padTop + (1f - reward) / 2f * chartHeight

        // --- сетка и подписи Y ---
        val gridRewards = listOf(1f, 0.5f, 0f, -0.5f, -1f)
        gridRewards.forEach { r ->
            val y = yPos(r)
            drawLine(
                color = if (r == 0f) gridColor else gridColor.copy(alpha = 0.5f),
                start = Offset(padLeft, y),
                end = Offset(padLeft + chartWidth, y),
                strokeWidth = if (r == 0f) 1.5.dp.toPx() else 0.5.dp.toPx(),
                pathEffect = if (r == 0f) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
            drawText(
                textMeasurer = textMeasurer,
                text = "%.1f".format(r),
                topLeft = Offset(2.dp.toPx(), y - 6.dp.toPx()),
                style = TextStyle(fontSize = 9.sp, color = labelColor),
            )
        }

        // --- кривая ---
        val curvePath = Path()
        points.forEachIndexed { i, p ->
            val pos = Offset(xPos(p.timestamp), yPos(p.reward.coerceIn(-1f, 1f)))
            if (i == 0) curvePath.moveTo(pos.x, pos.y) else curvePath.lineTo(pos.x, pos.y)
        }

        // --- заливка между кривой и нулем, обрезанная по знаку ---
        val zeroY = yPos(0f)
        val areaPath = Path().apply {
            addPath(curvePath)
            lineTo(xPos(points.last().timestamp), zeroY)
            lineTo(xPos(points.first().timestamp), zeroY)
            close()
        }
        clipRect(padLeft, padTop, padLeft + chartWidth, zeroY) {
            drawPath(
                areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(positiveColor.copy(alpha = 0.35f), Color.Transparent),
                    startY = padTop,
                    endY = zeroY,
                ),
            )
        }
        clipRect(padLeft, zeroY, padLeft + chartWidth, padTop + chartHeight) {
            drawPath(
                areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, negativeColor.copy(alpha = 0.35f)),
                    startY = zeroY,
                    endY = padTop + chartHeight,
                ),
            )
        }

        drawPath(curvePath, color = curveColor, style = Stroke(width = 1.5.dp.toPx()))

        // --- скользящее среднее (тренд сходимости) ---
        val maPath = Path()
        points.forEachIndexed { i, p ->
            val pos = Offset(xPos(p.timestamp), yPos(ma[i].coerceIn(-1f, 1f)))
            if (i == 0) maPath.moveTo(pos.x, pos.y) else maPath.lineTo(pos.x, pos.y)
        }
        drawPath(
            maPath,
            color = maColor,
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
            ),
        )

        // --- точки (рисуем только если их немного, иначе шум) ---
        if (points.size <= 80) {
            points.forEach { p ->
                drawCircle(
                    color = if (p.reward >= 0f) positiveColor else negativeColor,
                    radius = 3.dp.toPx(),
                    center = Offset(xPos(p.timestamp), yPos(p.reward.coerceIn(-1f, 1f))),
                )
            }
        }
    }
}

/** Скользящее среднее reward; окно усечено у начала ряда. */
private fun List<RewardPoint>.movingAverage(window: Int): List<Float> =
    List(size) { i ->
        val from = max(0, i - window + 1)
        subList(from, i + 1).map { it.reward }.average().toFloat()
    }
