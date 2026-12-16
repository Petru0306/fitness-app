package com.odyssey.fitnessapp.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.RoutineSummary
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.domain.RoutineRotation
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.HelmetMark
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** A routine with when it was last done (null: never). */
data class RoutineCardData(val routine: RoutineSummary, val lastDone: Instant?)

data class WorkoutHome(
    val routines: List<RoutineCardData>,
    /** The routine the start card offers: the one after the last done, else the first. */
    val next: RoutineCardData?,
    val journey: Journey,
)

class WorkoutHomeViewModel(
    private val routineRepository: RoutineRepository,
    private val workouts: WorkoutRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val home: StateFlow<WorkoutHome?> = combine(
        routineRepository.observeRoutines(),
        workouts.observeHistory(),
    ) { routines, history ->
        // History is newest first: the first entry per routine is its last time.
        val lastDone = mutableMapOf<String, Instant>()
        history.forEach { entry -> entry.routineId?.let { lastDone.getOrPut(it) { entry.startedAt } } }
        val cards = routines.map { RoutineCardData(it, lastDone[it.id]) }
        val nextId = RoutineRotation.next(routines.map { it.id }, lastDone)
        WorkoutHome(cards, cards.firstOrNull { it.routine.id == nextId }, Journey(history.size))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val active: StateFlow<Workout?> = workouts.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Starts (or resumes, if one is in progress) and then opens the workout screen. */
    fun start(routineId: String?, onStarted: () -> Unit) {
        viewModelScope.launch {
            workouts.start(routineId)
            onStarted()
        }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch {
            routineRepository.delete(id)
            sync.requestSync()
        }
    }
}

/**
 * The first screen after signing in, built around one action: start the next workout. The hero
 * card offers it (or the one in progress); routines and a free workout are below, one tap each.
 */
@Composable
fun WorkoutHomeScreen(
    viewModel: WorkoutHomeViewModel,
    onOpenWorkout: () -> Unit,
    onEditRoutine: (String?) -> Unit,
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<RoutineSummary?>(null) }
    val now = remember { Clock.System.now() }

    LazyColumn(
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        item(key = "header") { Header(now, home?.journey) }

        val h = home
        if (h == null) {
            item(key = "loading") { Loading(cards = 3, padding = 0.dp) }
            return@LazyColumn
        }
        val inProgress = active
        item(key = "hero") {
            when {
                inProgress != null -> HeroCard(
                    overline = Strings.workoutInProgress,
                    title = inProgress.routineName ?: Strings.freeWorkout,
                    subtitle = Strings.plural(inProgress.exercises.sumOf { e -> e.sets.size }, "serie făcută", "serii făcute"),
                    action = Strings.resume,
                    onAction = onOpenWorkout,
                )
                h.next != null -> HeroCard(
                    overline = Strings.nextStage,
                    title = h.next.routine.name,
                    subtitle = Strings.routineShape(h.next.routine.exerciseNames.size, h.next.routine.totalSets) +
                        " · " + Strings.lastDone(h.next.lastDone?.let { daysAgo(it, now) }),
                    detail = h.next.routine.exerciseNames.joinToString(" · "),
                    action = Strings.start,
                    onAction = { viewModel.start(h.next.routine.id, onOpenWorkout) },
                )
                else -> EmptyState(
                    title = Strings.noRoutinesTitle,
                    text = Strings.noRoutines,
                    actionLabel = Strings.createFirstRoutine,
                    onAction = { onEditRoutine(null) },
                )
            }
        }
        if (inProgress == null) {
            item(key = "quick") {
                SecondaryButton(
                    Strings.quickStart,
                    onClick = { viewModel.start(null, onOpenWorkout) },
                    icon = AppIcons.Add,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (h.routines.isNotEmpty()) {
            item(key = "routines-header") {
                SectionHeader(
                    Strings.routines,
                    modifier = Modifier.padding(top = Space.sm),
                    actionLabel = Strings.newRoutine,
                    onAction = { onEditRoutine(null) },
                )
            }
            items(h.routines, key = { it.routine.id }) { card ->
                RoutineCard(
                    card = card,
                    daysAgo = card.lastDone?.let { daysAgo(it, now) },
                    canStart = inProgress == null,
                    onStart = { viewModel.start(card.routine.id, onOpenWorkout) },
                    onEdit = { onEditRoutine(card.routine.id) },
                    onDelete = { deleting = card.routine },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    deleting?.let { routine ->
        ConfirmDialog(
            title = Strings.deleteRoutineTitle,
            text = "${routine.name}: ${Strings.deleteRoutineText}",
            confirmLabel = Strings.delete,
            onConfirm = {
                viewModel.deleteRoutine(routine.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

private fun daysAgo(then: Instant, now: Instant): Long {
    val zone = TimeZone.currentSystemDefault()
    return then.toLocalDateTime(zone).date.daysUntil(now.toLocalDateTime(zone).date).toLong()
}

/** Greeting, and the voyage in one line: where you are on the way to Ithaca. */
@Composable
private fun Header(now: Instant, journey: Journey?) {
    val hour = now.toLocalDateTime(TimeZone.currentSystemDefault()).hour
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = Space.lg, bottom = Space.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Strings.greeting(hour), style = MaterialTheme.typography.titleLarge)
            if (journey != null) {
                Text(
                    journey.current?.let { "${Strings.journey}: ${Strings.stageName(it.key)}" } ?: Strings.journeyNotStarted,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HelmetMark(Modifier.size(32.dp))
    }
}

@Composable
private fun HeroCard(
    overline: String,
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit,
    detail: String? = null,
) {
    OdysseyCard(Modifier.fillMaxWidth(), hero = true, contentPadding = PaddingValues(Space.lg)) {
        Text(overline.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Space.xs))
        Text(title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(Space.xxs))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (detail != null) {
            Spacer(Modifier.height(Space.sm))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Space.lg))
        PrimaryButton(action, onAction, icon = AppIcons.Play)
    }
}

@Composable
private fun RoutineCard(
    card: RoutineCardData,
    daysAgo: Long?,
    canStart: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val routine = card.routine
    OdysseyCard(
        modifier.fillMaxWidth(),
        onClick = onEdit,
        contentPadding = PaddingValues(start = Space.md, top = Space.sm, bottom = Space.sm, end = Space.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(routine.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    Strings.routineShape(routine.exerciseNames.size, routine.totalSets) + " · " + Strings.lastDone(daysAgo),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(AppIcons.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(Strings.edit) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(
                        text = { Text(Strings.delete, color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
            if (canStart) {
                FilledTonalIconButton(
                    onClick = onStart,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Palette.BronzeShadow,
                        contentColor = Palette.Bronze,
                    ),
                ) { Icon(AppIcons.Play, contentDescription = Strings.start) }
                Spacer(Modifier.width(Space.xxs))
            }
        }
    }
}
