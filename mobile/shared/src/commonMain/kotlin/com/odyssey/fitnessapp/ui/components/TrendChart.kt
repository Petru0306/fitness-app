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

/**
 * One series over time: a 2 px line in the theme's primary color, a recessive grid with three
 * labelled values, and the inspected day (last by default; tap or drag to move it) named above
 * the plot with a marker on the line. The list under the chart is its table view.
 */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    start: LocalDate,
    end: LocalDate,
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
        val firstDay = start.toEpochDays()
        val spanDays = (end.toEpochDays() - firstDay).coerceAtLeast(1)
        val ticks = listOf(low, (low + high) / 2, high)
        val description = "$title: ${points.size} · ${format(values.min())} – ${format(values.max())}"

        Canvas(
            Modifier.fillMaxWidth().height(200.dp).padding(top = Space.sm)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { offset -> selected = nearest(points, offset.x, size.width.toFloat(), 44.dp.toPx(), firstDay, spanDays) }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = nearest(points, change.position.x, size.width.toFloat(), 44.dp.toPx(), firstDay, spanDays)
                    }
                },
        ) {
            val plotLeft = 44.dp.toPx()
            val plotWidth = size.width - plotLeft
            val plotHeight = size.height - 4.dp.toPx()
            fun x(day: LocalDate) = plotLeft + plotWidth * (day.toEpochDays() - firstDay).toFloat() / spanDays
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
            // 2 px surface ring around an 8 px marker keeps it legible on top of the line.
            drawCircle(surface, radius = 6.dp.toPx(), center = Offset(sx, sy))
            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(sx, sy))
        }
        // The ends of the time axis, under the plot (which starts 44dp in, after the value labels).
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(start = 44.dp, top = Space.xxs),
        ) {
            listOf(start, end).distinct().forEach {
                Text(it.shortDate(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The point closest in time to a touch at [x]; mirrors the plot geometry (labels left of [plotLeft]). */
private fun nearest(points: List<TrendPoint>, x: Float, width: Float, plotLeft: Float, firstDay: Long, spanDays: Long): Int {
    val fraction = ((x - plotLeft) / (width - plotLeft)).coerceIn(0f, 1f)
    val day = firstDay + (fraction * spanDays).toLong()
    return points.indices.minByOrNull { abs(points[it].day.toEpochDays() - day) } ?: 0
}

