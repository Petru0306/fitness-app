package com.odyssey.fitnessapp.ui.progress

import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.data.health.RestingHeartRate
import com.odyssey.fitnessapp.data.health.HealthRepository
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.TrainingCalendar
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.StatTile
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.components.monthShort
import com.odyssey.fitnessapp.ui.components.shortDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate

class ProgressViewModel(private val workouts: WorkoutRepository, health: HealthRepository) : ViewModel() {
    val journey: StateFlow<Journey?> = workouts.observeFinishedCount().map { Journey(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val calendar: StateFlow<TrainingCalendar?> = workouts.observeWorkoutDays()
        .map { TrainingCalendar(it, workouts.today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** From the health store; null when not connected or nothing measured in the last 30 days. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val restingHeartRate: StateFlow<RestingHeartRate?> = health.accessChanges
        .mapLatest { health.latestRestingHeartRate() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun today() = workouts.today()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
    viewModel: ProgressViewModel,
    onOpenHistory: () -> Unit,
    onOpenBodyWeight: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenJourney: () -> Unit,
) {
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val journey by viewModel.journey.collectAsStateWithLifecycle()
    val resting by viewModel.restingHeartRate.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(Strings.progress) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.screen),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Spacer(Modifier.height(Space.xxs))
            if (calendar == null || journey == null) {
                Loading(cards = 2, padding = 0.dp)
            }
            journey?.let { j ->
                OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpenJourney, hero = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Strings.journeyTitle.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(Space.xs))
                    JourneyProgress(j)
                }
            }
            calendar?.let { CalendarCard(it) }
            OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Space.xxs)) {
                NavRow(AppIcons.History, Strings.workoutHistory, onOpenHistory)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.TrendingUp, Strings.bodyWeight, onOpenBodyWeight)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.Ruler, Strings.measurements, onOpenMeasurements)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.PhotoCamera, Strings.photos, onOpenPhotos)
            }
            resting?.let {
                OdysseyCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.restingHeartRate, style = MaterialTheme.typography.titleSmall)
                            Text(
                                it.day.dayLabel(viewModel.today()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("${it.bpm} ${Strings.bpm}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.md, vertical = Space.sm),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Space.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalendarCard(calendar: TrainingCalendar) {
    OdysseyCard(Modifier.fillMaxWidth()) {
        Text(Strings.gymDays, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            StatTile(Strings.weeks(calendar.currentWeekStreak), Strings.streakWeeks, Modifier.weight(1f), accent = calendar.currentWeekStreak > 0)
            StatTile(Strings.weeks(calendar.longestWeekStreak), Strings.longestStreak, Modifier.weight(1f))
            StatTile(Strings.days(calendar.activeDaysInLast(30)), Strings.last30Days, Modifier.weight(1f))
        }
        Text(
            Strings.streakHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xs, bottom = Space.sm),
        )
        Heatmap(calendar)
    }
}

private val CELL_MIN = 12.dp
private val GAP = 3.dp
private val DAY_LABELS_WIDTH = 16.dp
private val MONTH_LABELS_HEIGHT = 16.dp

/**
 * GitHub-style grid: one column per week (Monday on top), as many recent weeks as fit. One hue,
 * light to dark with the number of workouts that day; tap a day to read its count. Months are
 * labelled where they start.
 */
@Composable
private fun Heatmap(calendar: TrainingCalendar) {
    var selected by remember(calendar) { mutableStateOf<LocalDate?>(null) }
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val hue = MaterialTheme.colorScheme.primary
    val levels = listOf(empty, hue.copy(alpha = 0.4f), hue.copy(alpha = 0.7f), hue)
    val ring = MaterialTheme.colorScheme.onSurface
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth - DAY_LABELS_WIDTH
        val weeks = ((available + GAP) / (CELL_MIN + GAP)).toInt().coerceIn(4, 53)
        val cell: Dp = (available - GAP * (weeks - 1)) / weeks
        val grid = remember(calendar, weeks) { calendar.grid(weeks) }
        val active = grid.flatten().count { it != null && (calendar.countByDay[it] ?: 0) > 0 }
        val description = "${Strings.gymDays}: ${Strings.days(active)}"

        Column {
            Canvas(
                Modifier.fillMaxWidth().height(MONTH_LABELS_HEIGHT + cell * 7 + GAP * 6)
                    .semantics { contentDescription = description }
                    .pointerInput(grid, cell) {
                        detectTapGestures { offset ->
                            val step = (cell + GAP).toPx()
                            val column = ((offset.x - DAY_LABELS_WIDTH.toPx()) / step).toInt()
                            val row = ((offset.y - MONTH_LABELS_HEIGHT.toPx()) / step).toInt()
                            selected = grid.getOrNull(column)?.getOrNull(row)
                        }
                    },
            ) {
                val step = (cell + GAP).toPx()
                val left = DAY_LABELS_WIDTH.toPx()
                val top = MONTH_LABELS_HEIGHT.toPx()
                val size = cell.toPx()
                val radius = CornerRadius(2.dp.toPx())

                // Monday, Wednesday, Friday
                listOf(0 to "L", 2 to "Mi", 4 to "V").forEach { (row, label) ->
                    val text = measurer.measure(label, labelStyle as TextStyle)
                    drawText(text, topLeft = Offset(0f, top + row * step + (size - text.size.height) / 2f))
                }
                var lastLabelEnd = -1f
                grid.forEachIndexed { column, days ->
                    val first = days.first() ?: return@forEachIndexed
                    if (column == 0 || first.day <= 7) {
                        val x = left + column * step
                        val text = measurer.measure(first.monthShort(), labelStyle)
                        if (x > lastLabelEnd && x + text.size.width <= this.size.width) {
                            drawText(text, topLeft = Offset(x, 0f))
                            lastLabelEnd = x + text.size.width + 4.dp.toPx()
                        }
                    }
                    days.forEachIndexed { row, day ->
                        if (day == null) return@forEachIndexed
                        val count = calendar.countByDay[day] ?: 0
                        val topLeft = Offset(left + column * step, top + row * step)
                        drawRoundRect(levels[count.coerceAtMost(3)], topLeft, Size(size, size), radius)
                        if (day == selected) {
                            drawRoundRect(ring, topLeft, Size(size, size), radius, style = Stroke(2.dp.toPx()))
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(
                    selected?.let { Strings.workoutsOn(it.shortDate(), calendar.countByDay[it] ?: 0) } ?: Strings.tapADay,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Legend(levels, labelStyle)
            }
        }
    }
}

@Composable
private fun Legend(levels: List<Color>, style: TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GAP)) {
        Text(Strings.less, style = style, modifier = Modifier.padding(end = 2.dp))
        levels.forEach { color ->
            Canvas(Modifier.size(10.dp)) { drawRoundRect(color, cornerRadius = CornerRadius(2.dp.toPx())) }
        }
        Text(Strings.more, style = style, modifier = Modifier.padding(start = 2.dp))
    }
}
