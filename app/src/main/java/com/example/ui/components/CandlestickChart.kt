package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.CandleBar
import com.example.data.ChartRegionRect
import com.example.engine.TechnicalAnalysisEngine
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.WarningAmber

@Composable
fun InstitutionalCandlestickChart(
    candles: List<CandleBar>,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp,
    showEmas: Boolean = true,
    cropOverlay: ChartRegionRect? = null,
) {
    val visible = if (candles.size > 48) candles.takeLast(48) else candles
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (visible.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val padTop = 14f
        val padBottom = 14f
        val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

        val maxPrice = visible.maxOf { it.high }
        val minPrice = visible.minOf { it.low }
        val span = (maxPrice - minPrice).coerceAtLeast(1e-6)

        fun yFor(price: Double): Float = padTop + ((maxPrice - price) / span).toFloat() * usableH

        // Subtle institutional horizontal grid
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
        for (i in 0..4) {
            val gy = padTop + (usableH / 4f) * i
            drawLine(
                color = Color(0xFF1A2946),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = 1f,
                pathEffect = dash,
            )
        }

        val step = w / visible.size.toFloat()
        val bodyW = (step * 0.62f).coerceAtLeast(2.5f)

        visible.forEachIndexed { idx, bar ->
            val cx = idx * step + step * 0.5f
            val color = if (bar.isBullish) SignalCall else SignalPut

            // Wick
            drawLine(
                color = color.copy(alpha = 0.85f),
                start = Offset(cx, yFor(bar.high)),
                end = Offset(cx, yFor(bar.low)),
                strokeWidth = 1.6f,
            )
            // Body
            val topY = yFor(maxOf(bar.open, bar.close))
            val botY = yFor(minOf(bar.open, bar.close))
            val rectH = (botY - topY).coerceAtLeast(2f)
            drawRect(
                color = color,
                topLeft = Offset(cx - bodyW / 2f, topY),
                size = Size(bodyW, rectH),
            )
        }

        if (showEmas && visible.size >= 10) {
            val closes = visible.map { it.close }
            val ema9 = TechnicalAnalysisEngine.calculateEma(closes, 9)
            val ema21 = TechnicalAnalysisEngine.calculateEma(closes, 21)

            val p9 = Path()
            val p21 = Path()
            ema9.forEachIndexed { i, v ->
                val x = i * step + step * 0.5f
                val y = yFor(v)
                if (i == 0) p9.moveTo(x, y) else p9.lineTo(x, y)
            }
            ema21.forEachIndexed { i, v ->
                val x = i * step + step * 0.5f
                val y = yFor(v)
                if (i == 0) p21.moveTo(x, y) else p21.lineTo(x, y)
            }
            drawPath(p9, color = ElectricCyan, style = Stroke(width = 2.4f))
            drawPath(p21, color = WarningAmber, style = Stroke(width = 2.2f))
        }

        // Optional manual chart scan region reticle overlay
        if (cropOverlay != null) {
            val left = w * cropOverlay.leftPct
            val top = h * cropOverlay.topPct
            val right = w * cropOverlay.rightPct
            val bottom = h * cropOverlay.bottomPct
            drawRect(
                color = ElectricBlue.copy(alpha = 0.08f),
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(4f), (bottom - top).coerceAtLeast(4f)),
            )
            drawRect(
                color = ElectricCyan,
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(4f), (bottom - top).coerceAtLeast(4f)),
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)),
            )
            // Corner brackets
            val arm = 18f
            val corners = listOf(
                Pair(Offset(left, top), Pair(Offset(left + arm, top), Offset(left, top + arm))),
                Pair(Offset(right, top), Pair(Offset(right - arm, top), Offset(right, top + arm))),
                Pair(Offset(left, bottom), Pair(Offset(left + arm, bottom), Offset(left, bottom - arm))),
                Pair(Offset(right, bottom), Pair(Offset(right - arm, bottom), Offset(right, bottom - arm))),
            )
            corners.forEach { (origin, ends) ->
                drawLine(ElectricCyan, origin, ends.first, strokeWidth = 4f)
                drawLine(ElectricCyan, origin, ends.second, strokeWidth = 4f)
            }
        }
    }
}

@Composable
fun EquityCurveChart(
    points: List<Double>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (points.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val pad = 16f
        val usableH = (h - pad * 2).coerceAtLeast(1f)
        val minV = points.minOrNull() ?: 0.0
        val maxV = points.maxOrNull() ?: 1.0
        val span = (maxV - minV).coerceAtLeast(1e-4)

        val zeroY = pad + ((maxV - 0.0) / span).toFloat().coerceIn(0f, 1f) * usableH
        drawLine(
            color = Color(0xFF283A5E),
            start = Offset(0f, zeroY),
            end = Offset(w, zeroY),
            strokeWidth = 1.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
        )

        val path = Path()
        val step = w / (points.size - 1).toFloat()
        points.forEachIndexed { idx, value ->
            val x = idx * step
            val y = pad + ((maxV - value) / span).toFloat() * usableH
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val strokeColor = if (points.last() >= 0.0) SignalCall else SignalPut
        drawPath(path, color = strokeColor, style = Stroke(width = 3f))
    }
}
