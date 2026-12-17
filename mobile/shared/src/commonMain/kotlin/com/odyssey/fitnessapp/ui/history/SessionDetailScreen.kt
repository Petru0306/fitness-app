package com.odyssey.fitnessapp.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.data.health.HeartRateSummary
import com.odyssey.fitnessapp.data.repository.LoggedSet
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.SessionRecord
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutExercise
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.LaurelWreath
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.StatDivider
import com.odyssey.fitnessapp.ui.components.StatTile
import com.odyssey.fitnessapp.ui.components.groupThousands
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.longDateTime
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SessionDetailState {
    data object Loading : SessionDetailState
    data object Gone : SessionDetailState
    data class Loaded(val workout: Workout) : SessionDetailState
}

data class WorkoutHealth(val heartRate: HeartRateSummary?, val activeKcalX100: Long?)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionDetailViewModel(
    private val sessionId: String,
    private val workouts: WorkoutRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
    health: HealthRepository,
) : ViewModel() {
    val state: StateFlow<SessionDetailState> = workouts.observeWorkout(sessionId)
        .map { if (it == null) SessionDetailState.Gone else SessionDetailState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionDetailState.Loading)

    /**
     * The records this workout set (per exercise, its best set if it beat every earlier workout —
     * the same provisional Epley rule as the live mark and the summary), recomputed when its sets change.
     */
    val records: StateFlow<Map<String, SessionRecord>> = workouts.observeWorkout(sessionId)
        .map { w -> w?.exercises?.map { e -> e.sets } }
        .distinctUntilChanged()
        .mapLatest { sets -> if (sets == null) emptyMap() else workouts.records(sessionId).associateBy { it.exerciseId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Heart rate and calories from the health store during the workout; null when there's none. */
    val healthDuring: StateFlow<WorkoutHealth?> = combine(
        workouts.observeWorkout(sessionId).map { w -> w?.endedAt?.let { w.startedAt to it } }.distinctUntilChanged(),
        health.accessChanges,
    ) { range, _ -> range }
        .mapLatest { range ->
            range?.let { (start, end) ->
                WorkoutHealth(health.heartRateDuring(start, end), health.activeCaloriesDuringX100(start, end))
                    .takeIf { it.heartRate != null || it.activeKcalX100 != null }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun delete() {
        viewModelScope.launch {
            workouts.delete(sessionId)
            sync.requestSync()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(viewModel: SessionDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val records by viewModel.records.collectAsStateWithLifecycle()
    val healthDuring by viewModel.healthDuring.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    val workout = when (val s = state) {
        SessionDetailState.Loading -> null
        SessionDetailState.Gone -> {
            // Deleted here or by a sync from another device.
            LaunchedEffect(Unit) { onBack() }
            return
        }
        is SessionDetailState.Loaded -> s.workout
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        workout?.let { it.routineName ?: Strings.freeWorkout } ?: "",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (workout != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(AppIcons.Delete, Strings.delete) }
                    }
                },
            )
        },
    ) { padding ->
        if (workout == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "summary") { SummaryCard(workout, unit, healthDuring) }
            items(workout.exercises.filter { it.sets.isNotEmpty() }, key = { it.exerciseId }) { exercise ->
                ExerciseSetsCard(exercise, unit, records[exercise.exerciseId])
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = Strings.deleteWorkoutTitle,
            text = Strings.deleteWorkoutText,
            confirmLabel = Strings.delete,
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * When it was, then its numbers as a stat strip (the same equal columns and hairlines as the
 * streak in Progress): duration, working sets, volume; under them, what the watch saw, if anything.
 */
@Composable
private fun SummaryCard(workout: Workout, unit: WeightUnit, health: WorkoutHealth?) {
    val working = workout.exercises.flatMap { it.sets }.filter { !it.warmup }
    val volumeMilli = working.sumOf { it.weightMilli * it.reps }
    OdysseyCard(Modifier.fillMaxWidth()) {
        FieldCaption(workout.startedAt.longDateTime())
        Spacer(Modifier.height(Space.md))
        StatStrip {
            val duration = workout.endedAt?.let { (it - workout.startedAt).humanize() } ?: "—"
            StatTile(duration, Strings.duration, Modifier.weight(1f))
            StatDivider()
            StatTile(working.size.toString(), Strings.workingSetsLabel, Modifier.weight(1f))
            StatDivider()
            StatTile(groupThousands(unit.fromMilli(volumeMilli) / 100), Strings.volume, Modifier.weight(1f), unit = unit.label)
        }
        val heartRate = health?.heartRate
        val kcal = health?.activeKcalX100
        if (heartRate != null || kcal != null) {
            HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(vertical = Space.md))
            StatStrip {
                // Always three columns, so these line up under the numbers above.
                if (heartRate != null) {
                    StatTile(heartRate.avgBpm.toString(), Strings.heartRateAvg, Modifier.weight(1f), unit = Strings.bpm)
                    StatDivider()
                    StatTile(heartRate.maxBpm.toString(), Strings.heartRateMax, Modifier.weight(1f), unit = Strings.bpm)
                } else {
                    Spacer(Modifier.weight(2f))
                }
                if (kcal != null) {
                    if (heartRate != null) StatDivider()
                    StatTile(formatWhole(kcal), Strings.burnedActive, Modifier.weight(1f), unit = Strings.kcal)
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatStrip(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically, content = content)
}

private val DiscSize = 28.dp
private val WeightColumn = 88.dp
private val RepsColumn = 48.dp

/**
 * An exercise and its sets as a small table — set, weight, reps, 1RM — every row on the same
 * columns: the set's number in a disc as in the workout (a flame for a warm-up, bronze for the
 * record, which carries the laurel instead of its 1RM).
 */
@Composable
private fun ExerciseSetsCard(exercise: WorkoutExercise, unit: WeightUnit, record: SessionRecord?) {
    // The record is the exercise's best working set; with ties, the first one that reached it.
    val recordSetId = record?.let { r ->
        exercise.sets.firstOrNull { !it.warmup && it.weightMilli == r.weightMilli && it.reps == r.reps }?.id
    }
    OdysseyCard(Modifier.fillMaxWidth()) {
        Text(exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(Space.sm))
        SetColumns(
            set = { FieldCaption(Strings.setColumn) },
            weight = { FieldCaption(unit.label) },
            reps = { FieldCaption(Strings.reps) },
            trailing = { FieldCaption(Strings.estimatedOneRm) },
        )
        exercise.sets.forEachIndexed { index, set ->
            if (index > 0) HorizontalDivider(color = Odyssey.hairline)
            SessionSetRow(set, unit, record = set.id == recordSetId)
        }
    }
}

/** The four columns every row of the table shares, the header included. */
@Composable
private fun SetColumns(
    set: @Composable () -> Unit,
    weight: @Composable () -> Unit,
    reps: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Cell(DiscSize + Space.sm, Alignment.CenterStart, set)
        Cell(WeightColumn, Alignment.CenterEnd, weight)
        Cell(RepsColumn, Alignment.CenterEnd, reps)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
}

@Composable
private fun Cell(width: Dp, alignment: Alignment, content: @Composable () -> Unit) {
    Box(Modifier.width(width), contentAlignment = alignment) { content() }
}

@Composable
private fun SessionSetRow(set: LoggedSet, unit: WeightUnit, record: Boolean) {
    val numbers = MaterialTheme.typography.bodyLarge.merge(TabularNumbers)
    SetColumns(
        modifier = Modifier.padding(vertical = Space.xs),
        set = {
            val (disc, ink, edge) = when {
                record -> Triple(Palette.Bronze, Palette.BronzeInk, Palette.Bronze)
                set.warmup -> Triple(Odyssey.warningContainer, Odyssey.warning, Odyssey.warningContainer)
                else -> Triple(Palette.Hull, MaterialTheme.colorScheme.onSurface, Palette.Stone)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(DiscSize).background(disc, CircleShape).border(BorderStroke(1.dp, edge), CircleShape),
            ) {
                if (set.warmup) {
                    Icon(AppIcons.Flame, contentDescription = Strings.warmupSet, tint = ink, modifier = Modifier.size(16.dp))
                } else {
                    Text(set.setNumber.toString(), style = MaterialTheme.typography.labelMedium.merge(TabularNumbers), color = ink)
                }
            }
        },
        weight = {
            Text(
                unit.format(set.weightMilli, withUnit = false),
                style = numbers,
                color = if (set.warmup) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            )
        },
        reps = {
            Text(
                "× ${set.reps}",
                style = numbers,
                color = if (set.warmup) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            )
        },
        trailing = {
            when {
                // Kleos: the glory of a record, crowned with laurel.
                record -> Row(verticalAlignment = Alignment.CenterVertically) {
                    LaurelWreath(Modifier.size(width = 20.dp, height = 18.dp), color = Palette.BronzeLight, description = Strings.kleosMeaning)
                    Spacer(Modifier.width(Space.xxs))
                    Text(Strings.kleos.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight)
                }
                !set.warmup && set.weightMilli > 0 -> Text(
                    unit.formatDerived(Progression.epleyMilli(set.weightMilli, set.reps), withUnit = false),
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
