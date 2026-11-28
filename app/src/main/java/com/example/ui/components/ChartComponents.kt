package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.model.StockCandle
import com.example.ui.theme.BearRedBright
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.GoldAccent
import kotlin.math.max

@Composable
fun MiniSparklineChart(
    prices: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (isPositive) BullGreenBright else BearRedBright
    Canvas(modifier = modifier) {
        if (prices.size < 2) return@Canvas
        val minPrice = prices.minOrNull() ?: return@Canvas
        val maxPrice = prices.maxOrNull() ?: return@Canvas
        val range = max(0.0001, maxPrice - minPrice)

        val stepX = size.width / (prices.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()

        prices.forEachIndexed { index, price ->
            val x = index * stepX
            val normalizedY = ((price - minPrice) / range).toFloat()
            val y = size.height - (normalizedY * size.height * 0.8f + size.height * 0.1f)
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun InteractiveStockChart(
    candles: List<StockCandle>,
    showCandlesticks: Boolean,
    entryPriceUsd: Double? = null,
    liquidationPriceUsd: Double? = null,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val bullColor = BullGreenBright
    val bearColor = BearRedBright

    Canvas(modifier = modifier) {
        if (candles.isEmpty()) return@Canvas

        val allValues = buildList {
            candles.forEach {
                add(it.high)
                add(it.low)
            }
            if (entryPriceUsd != null) add(entryPriceUsd)
            if (liquidationPriceUsd != null) add(liquidationPriceUsd)
        }
        val minVal = allValues.minOrNull() ?: return@Canvas
        val maxVal = allValues.maxOrNull() ?: return@Canvas
        val range = max(0.0001, maxVal - minVal)

        fun toY(price: Double): Float {
            val norm = ((price - minVal) / range).toFloat()
            return size.height * 0.92f - (norm * size.height * 0.84f)
        }

        // Subtle horizontal grid lines
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..3) {
            val y = size.height * (0.12f + i * 0.25f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        if (showCandlesticks) {
            val slotWidth = size.width / candles.size.coerceAtLeast(1)
            val bodyWidth = (slotWidth * 0.58f).coerceIn(3.dp.toPx(), 14.dp.toPx())

            candles.forEachIndexed { idx, c ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val isBull = c.close >= c.open
                val color = if (isBull) bullColor else bearColor

                val highY = toY(c.high)
                val lowY = toY(c.low)
                val openY = toY(c.open)
                val closeY = toY(c.close)

                // Wick
                drawLine(
                    color = color,
                    start = Offset(centerX, highY),
                    end = Offset(centerX, lowY),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Body
                val topY = minOf(openY, closeY)
                val rectHeight = max(2.5.dp.toPx(), kotlin.math.abs(closeY - openY))
                drawRoundRect(
                    color = color,
                    topLeft = Offset(centerX - bodyWidth / 2f, topY),
                    size = Size(bodyWidth, rectHeight),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        } else {
            val isPositive = candles.last().close >= candles.first().open
            val lineColor = if (isPositive) bullColor else bearColor
            val stepX = size.width / (candles.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()

            candles.forEachIndexed { idx, c ->
                val x = idx * stepX
                val y = toY(c.close)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Entry Price Marker
        if (entryPriceUsd != null) {
            val entryY = toY(entryPriceUsd)
            drawLine(
                color = GoldAccent,
                start = Offset(0f, entryY),
                end = Offset(size.width, entryY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f)
            )
        }

        // Liquidation Warning Line
        if (liquidationPriceUsd != null) {
            val liqY = toY(liquidationPriceUsd)
            drawLine(
                color = bearColor,
                start = Offset(0f, liqY),
                end = Offset(size.width, liqY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
        }
    }
}

data class SectorSlice(
    val sector: String,
    val amountUsd: Double,
    val color: Color
)

@Composable
fun SectorAllocationBar(
    slices: List<SectorSlice>,
    modifier: Modifier = Modifier
) {
    val total = slices.sumOf { it.amountUsd }
    if (total <= 0.0) return

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            slices.forEach { slice ->
                val weight = (slice.amountUsd / total).toFloat().coerceAtLeast(0.03f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .height(12.dp)
                        .background(slice.color)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            slices.take(4).forEach { slice ->
                val pct = ((slice.amountUsd / total) * 100.0).toInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(slice.color)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "${slice.sector} $pct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
