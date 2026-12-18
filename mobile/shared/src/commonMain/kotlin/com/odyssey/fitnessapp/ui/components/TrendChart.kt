package com.odyssey.fitnessapp.ui.components

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.formatSignedHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** One value per day, in hundredths of the unit shown (kg/lbs, cm/in, %). */
data class TrendPoint(val day: LocalDate, val hundredths: Long)

/** Up to this many points each get a marker; beyond it they would run together, and the line is enough. */
private const val MAX_MARKED_POINTS = 20

/** The value labels' column, left of the plot. */
private val AxisWidth = 44.dp

/** Room between the plot's edges and the first and last point, so their markers are never cut. */
private val PlotInset = 12.dp

/**
 * Where [day] falls on a time axis running from [first] to [last], 0..1. With a single day there
 * is no axis to speak of: the point sits in the middle.
 */
internal fun axisFraction(day: LocalDate, first: LocalDate, last: LocalDate): Float {
    val span = last.toEpochDays() - first.toEpochDays()
    return if (span <= 0) 0.5f else (day.toEpochDays() - first.toEpochDays()).toFloat() / span
}

/** The index of the point closest to a touch at [fraction] of the axis; [points] are oldest first. */
internal fun nearestPoint(points: List<TrendPoint>, fraction: Float): Int {
    if (points.isEmpty()) return 0
    val first = points.first().day
    val last = points.last().day
    return points.indices.minBy { abs(axisFraction(points[it].day, first, last) - fraction) }
}

/**
 * One series over time ([points] oldest first): a 2 px line in the theme's primary color, a
 * recessive grid with three labelled values, and the inspected day (last by default; tap or drag
 * to move it) named above the plot with a larger marker. The time axis runs from the first point to
 * the last, whatever period was asked for, so a few entries fill the plot instead of huddling at
 * one end; while they are few, each has its own marker. The list under the chart is its table view.
 */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    unitLabel: String,
    title: String,
    emptyText: String,
    modifier: Modifier = Modifier,
) {
    fun format(hundredths: Long) = formatHundredths(hundredths) + " " + unitLabel
    var selected by remember(points) { mutableStateOf(points.lastIndex) }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()

    Column(modifier) {
        val point = points.getOrNull(selected)
        if (point == null) {
            EmptyState(emptyText)
            return@Column
        }
        Text(format(point.hundredths), style = MaterialTheme.typography.headlineSmall.merge(TabularNumbers))
        val first = points.first()
        val delta = point.hundredths - first.hundredths
        Text(
            buildString {
                append(point.day.shortDate())
                if (point != first) {
                    append(" · ")
                    append(Strings.change(formatSignedHundredths(delta) + " " + unitLabel))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Values in hundredths of the shown unit; the y-range gets whole-unit padding so the line
        // never sits on the frame, and a flat series still has height.
        val values = points.map { it.hundredths }
        val low = floor((values.min() - 100) / 100.0).toLong() * 100
        val high = ceil((values.max() + 100) / 100.0).toLong() * 100
        val last = points.last()
        val ticks = listOf(low, (low + high) / 2, high)
        val description = "$title: ${points.size} · ${format(values.min())} – ${format(values.max())}"

        Canvas(
            Modifier.fillMaxWidth().height(200.dp).padding(top = Space.sm)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { offset -> selected = nearestPoint(points, touchFraction(offset.x)) }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ -> selected = nearestPoint(points, touchFraction(change.position.x)) }
                },
        ) {
            val plotLeft = AxisWidth.toPx()
            val inset = PlotInset.toPx()
            val plotWidth = size.width - plotLeft - 2 * inset
            val plotHeight = size.height - 4.dp.toPx()
            fun x(day: LocalDate) = plotLeft + inset + plotWidth * axisFraction(day, first.day, last.day)
            fun y(hundredths: Long) = plotHeight * (1f - (hundredths - low).toFloat() / (high - low)) + 2.dp.toPx()

            ticks.forEach { t ->
                val ty = y(t)
                drawLine(gridColor, Offset(plotLeft, ty), Offset(size.width, ty), strokeWidth = 1.dp.toPx())
                val text = measurer.measure(formatHundredths(t), labelStyle as TextStyle)
                drawText(text, topLeft = Offset(0f, (ty - text.size.height / 2f).coerceIn(0f, size.height - text.size.height)))
            }

            val path = Path()
            points.forEachIndexed { i, p ->
                val px = x(p.day)
                val py = y(values[i])
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            if (points.size > 1) {
                drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            val sx = x(point.day)
            val sy = y(values[selected])
            drawLine(gridColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.dp.toPx())
            // A surface ring around each marker keeps it legible on top of the line; the inspected one is larger.
            fun marker(cx: Float, cy: Float, radius: Float) {
                drawCircle(surface, radius = radius + 2.dp.toPx(), center = Offset(cx, cy))
                drawCircle(lineColor, radius = radius, center = Offset(cx, cy))
            }
            if (points.size <= MAX_MARKED_POINTS) {
                points.forEachIndexed { i, p -> if (i != selected) marker(x(p.day), y(values[i]), 3.dp.toPx()) }
            }
            marker(sx, sy, 5.dp.toPx())
        }
        // The ends of the time axis, under the plot; a single day stands under its point, in the middle.
        Row(
            horizontalArrangement = if (first.day == last.day) Arrangement.Center else Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(start = AxisWidth, top = Space.xxs),
        ) {
            listOf(first.day, last.day).distinct().forEach {
                Text(it.shortDate(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A touch at [x] as a fraction of the time axis; mirrors the plot geometry (value labels, then the inset). */
private fun PointerInputScope.touchFraction(x: Float): Float {
    val left = AxisWidth.toPx() + PlotInset.toPx()
    val width = size.width - left - PlotInset.toPx()
    return ((x - left) / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
}

