package com.odyssey.fitnessapp.ui.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.BodyWeightPoint
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.domain.parseHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.ui.components.shortDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

enum class WeightRange(val days: Int?) { MONTH(30), QUARTER(91), YEAR(365), ALL(null) }

class BodyWeightViewModel(
    private val bodyWeight: BodyWeightRepository,
    private val nutrition: NutritionRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val points: StateFlow<List<BodyWeightPoint>?> = bodyWeight.observeDaily()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun today(): LocalDate = nutrition.today()

    fun isValid(weightMilli: Long) = bodyWeight.isValid(weightMilli)

    fun log(day: LocalDate, weightMilli: Long) {
        viewModelScope.launch {
            bodyWeight.log(day, weightMilli)
            sync.requestSync()
        }
    }

    fun delete(day: LocalDate) {
        viewModelScope.launch {
            bodyWeight.delete(day)
            sync.requestSync()
        }
    }
}

/** The dialog's subject: a new weight (day can be changed) or an existing day's weight. */
private data class WeightEdit(val day: LocalDate, val weightMilli: Long?, val existing: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyWeightScreen(viewModel: BodyWeightViewModel, onBack: () -> Unit) {
    val points by viewModel.points.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf(WeightRange.QUARTER) }
    var editing by remember { mutableStateOf<WeightEdit?>(null) }
    val today = viewModel.today()

    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.bodyWeight) }, navigationIcon = { BackButton(onBack) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                val todays = points?.lastOrNull()?.takeIf { it.day == today }
                editing = WeightEdit(today, todays?.weightMilli ?: points?.lastOrNull()?.weightMilli, existing = todays != null)
            }) { Icon(AppIcons.Add, contentDescription = Strings.logWeight) }
        },
    ) { padding ->
        val all = points.orEmpty()
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (points != null && all.isEmpty()) {
                item { EmptyState(Strings.noBodyWeight) }
            }
            if (all.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeightRange.entries.forEach { r ->
                            FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r.label()) })
                        }
                    }
                }
                item {
                    val start = range.days?.let { today.minus(DatePeriod(days = it - 1)) }
                    val visible = if (start == null) all else all.filter { it.day >= start }
                    Card(Modifier.fillMaxWidth()) {
                        WeightChart(visible, start ?: all.first().day, today, unit, Modifier.padding(16.dp))
                    }
                }
                item {
                    Text(Strings.entries, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                }
                items(all.asReversed(), key = { it.day.toString() }) { point ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .clickable { editing = WeightEdit(point.day, point.weightMilli, existing = true) }
                            .padding(vertical = 12.dp),
                    ) {
                        Text(point.day.dayLabel(today), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(unit.format(point.weightMilli), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }

    editing?.let { edit ->
        WeightDialog(
            edit = edit,
            unit = unit,
            today = today,
            isValid = viewModel::isValid,
            onSave = { day, milli ->
                viewModel.log(day, milli)
                editing = null
            },
            onDelete = { day ->
                viewModel.delete(day)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

private fun WeightRange.label() = when (this) {
    WeightRange.MONTH -> Strings.range1m
    WeightRange.QUARTER -> Strings.range3m
    WeightRange.YEAR -> Strings.range1y
    WeightRange.ALL -> Strings.rangeAll
}

/**
 * One series over time: a 2 px line in the theme's primary color, a recessive grid with three
 * labelled values, and the inspected day (last by default; tap or drag to move it) named above
 * the plot with a marker on the line. The list under the chart is its table view.
 */
@Composable
private fun WeightChart(points: List<BodyWeightPoint>, start: LocalDate, end: LocalDate, unit: WeightUnit, modifier: Modifier) {
    var selected by remember(points) { mutableStateOf(points.lastIndex) }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()

    Column(modifier) {
        val point = points.getOrNull(selected)
        if (point == null) {
            EmptyState(Strings.noBodyWeight)
            return@Column
        }
        Text(unit.format(point.weightMilli), style = MaterialTheme.typography.headlineSmall)
        val first = points.first()
        val delta = unit.fromMilli(point.weightMilli) - unit.fromMilli(first.weightMilli)
        Text(
            buildString {
                append(point.day.shortDate())
                if (point != first) {
                    append(" · ")
                    append(Strings.change((if (delta > 0) "+" else if (delta < 0) "−" else "") + formatHundredths(abs(delta)) + " " + unit.label))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Values in the user's unit (hundredths); the y-range gets whole-unit padding so the line
        // never sits on the frame, and a flat series still has height.
        val values = points.map { unit.fromMilli(it.weightMilli) }
        val low = floor((values.min() - 100) / 100.0).toLong() * 100
        val high = ceil((values.max() + 100) / 100.0).toLong() * 100
        val firstDay = start.toEpochDays()
        val spanDays = (end.toEpochDays() - firstDay).coerceAtLeast(1)
        val ticks = listOf(low, (low + high) / 2, high)
        val description = "${Strings.bodyWeight}: ${points.size} · ${unit.format(points.minOf { it.weightMilli })} – ${unit.format(points.maxOf { it.weightMilli })}"

        Canvas(
            Modifier.fillMaxWidth().height(200.dp).padding(top = 12.dp)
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
    }
}

/** The point closest in time to a touch at [x]; mirrors the plot geometry (labels left of [plotLeft]). */
private fun nearest(points: List<BodyWeightPoint>, x: Float, width: Float, plotLeft: Float, firstDay: Long, spanDays: Long): Int {
    val fraction = ((x - plotLeft) / (width - plotLeft)).coerceIn(0f, 1f)
    val day = firstDay + (fraction * spanDays).toLong()
    return points.indices.minByOrNull { abs(points[it].day.toEpochDays() - day) } ?: 0
}

@Composable
private fun WeightDialog(
    edit: WeightEdit,
    unit: WeightUnit,
    today: LocalDate,
    isValid: (Long) -> Boolean,
    onSave: (LocalDate, Long) -> Unit,
    onDelete: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var day by remember { mutableStateOf(edit.day) }
    var text by remember { mutableStateOf(edit.weightMilli?.let { formatHundredths(unit.fromMilli(it)) }.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val milli = parseHundredths(text)?.let(unit::toMilli)
    val valid = milli != null && isValid(milli)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.logWeight) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.day, modifier = Modifier.weight(1f))
                    if (!edit.existing) {
                        IconButton(onClick = { day = day.minus(DatePeriod(days = 1)) }) {
                            Icon(AppIcons.ChevronLeft, contentDescription = Strings.previousDay)
                        }
                    }
                    Text(day.dayLabel(today))
                    if (!edit.existing) {
                        IconButton(onClick = { day = day.plus(DatePeriod(days = 1)) }, enabled = day < today) {
                            Icon(AppIcons.ChevronRight, contentDescription = Strings.nextDay)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    suffix = { Text(unit.label) },
                    isError = text.isNotEmpty() && !valid,
                    supportingText = { if (text.isNotEmpty() && !valid) Text(Strings.bodyWeightInvalid) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { milli?.let { onSave(day, it) } }, enabled = valid) { Text(Strings.save) }
        },
        dismissButton = {
            Row {
                if (edit.existing) {
                    TextButton(onClick = { confirmDelete = true }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = Strings.deleteWeightTitle,
            text = "${day.dayLabel(today)}: ${edit.weightMilli?.let(unit::format).orEmpty()}",
            confirmLabel = Strings.delete,
            onConfirm = { onDelete(day) },
            onDismiss = { confirmDelete = false },
        )
    }
}
