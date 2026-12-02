package com.xaarlox.microgrid_ems.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xaarlox.microgrid_ems.ui.util.formatNumber
import kotlin.math.max
import kotlin.math.min

/** Chart data series */
data class ChartSeries(
    val label: String,
    val color: Color,
    val values: List<Double>
)

private data class YRange(val min: Double, val max: Double) {
    val span: Double get() = (max - min).takeIf { it > 1e-6 } ?: 1.0
    fun toY(value: Double, height: Float): Float = ((max - value) / span * height).toFloat()
}

private fun rangeOf(series: List<ChartSeries>, fixedMin: Double?, fixedMax: Double?): YRange? {
    val all = series.flatMap { it.values }
    if (all.isEmpty()) return null
    val lo = fixedMin ?: min(all.min(), 0.0)
    val hi = fixedMax ?: max(all.max(), lo + 1.0)
    return YRange(lo, hi * if (fixedMax == null) 1.05 else 1.0)
}

/**
 * Line chart drawn on Canvas (no third-party libraries).
 * Supports negative values (e.g. grid export) — a zero line is drawn in that case
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 180.dp,
    unit: String = "кВт",
    startLabel: String? = null,
    endLabel: String? = null,
    fixedMin: Double? = null,
    fixedMax: Double? = null
) {
    val range = rangeOf(series, fixedMin, fixedMax)
    if (range == null || series.all { it.values.size < 2 }) {
        ChartPlaceholder(chartHeight, modifier)
        return
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val zeroColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier) {
        Row {
            AxisLabels(range, unit, chartHeight)
            Canvas(
                Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .semantics {
                        contentDescription = "Графік: " + series.joinToString { it.label }
                    }
            ) {
                drawGrid(gridColor)
                if (range.min < 0 && range.max > 0) drawZeroLine(range, zeroColor)
                series.forEach { s ->
                    if (s.values.size < 2) return@forEach
                    val stepX = size.width / (s.values.size - 1)
                    val path = Path()
                    s.values.forEachIndexed { i, v ->
                        val x = i * stepX
                        val y = range.toY(v, size.height)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = s.color,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
        TimeLabels(startLabel, endLabel)
        ChartLegend(series.map { it.label to it.color })
    }
}

/**
 * Grouped bar chart (e.g. hourly generation vs consumption).
 * All series must have the same number of values
 */
@Composable
fun BarChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 180.dp,
    unit: String = "кВт·год",
    startLabel: String? = null,
    endLabel: String? = null
) {
    val range = rangeOf(series, 0.0, null)
    val groups = series.maxOfOrNull { it.values.size } ?: 0
    if (range == null || groups == 0) {
        ChartPlaceholder(chartHeight, modifier)
        return
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier) {
        Row {
            AxisLabels(range, unit, chartHeight)
            Canvas(
                Modifier
                    .weight(1f)
                    .height(chartHeight)
                    .semantics {
                        contentDescription =
                            "Стовпчиковий графік: " + series.joinToString { it.label }
                    }
            ) {
                drawGrid(gridColor)
                val groupWidth = size.width / groups
                val barWidth = groupWidth * 0.8f / series.size
                for (g in 0 until groups) {
                    series.forEachIndexed { si, s ->
                        val value = s.values.getOrNull(g) ?: return@forEachIndexed
                        val top = range.toY(value, size.height)
                        val left = g * groupWidth + groupWidth * 0.1f + si * barWidth
                        drawRect(
                            color = s.color,
                            topLeft = Offset(left, top),
                            size = Size(barWidth * 0.9f, size.height - top)
                        )
                    }
                }
            }
        }
        TimeLabels(startLabel, endLabel)
        ChartLegend(series.map { it.label to it.color })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartLegend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(color, CircleShape)
                )
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun AxisLabels(range: YRange, unit: String, chartHeight: Dp) {
    Column(
        modifier = Modifier
            .height(chartHeight)
            .width(44.dp)
            .padding(end = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End
    ) {
        val labelStyle = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(formatNumber(range.max, 0), style = labelStyle, color = color)
        Text(unit, style = labelStyle, color = color)
        Text(formatNumber(range.min, 0), style = labelStyle, color = color)
    }
}

@Composable
private fun TimeLabels(start: String?, end: String?) {
    if (start == null && end == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 44.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val style = MaterialTheme.typography.labelSmall
        Text(start.orEmpty(), style = style)
        Text(end.orEmpty(), style = style)
    }
}

@Composable
private fun ChartPlaceholder(chartHeight: Dp, modifier: Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(chartHeight), contentAlignment = Alignment.Center
    ) {
        Text(
            "Недостатньо даних для графіка",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun DrawScope.drawGrid(color: Color) {
    for (i in 0..4) {
        val y = size.height * i / 4f
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
}

private fun DrawScope.drawZeroLine(range: YRange, color: Color) {
    val y = range.toY(0.0, size.height)
    drawLine(
        color = color,
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 1.5f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
    )
}