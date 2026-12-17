package com.odyssey.fitnessapp.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.scale
import com.odyssey.fitnessapp.domain.Canto
import com.odyssey.fitnessapp.domain.DayPart
import com.odyssey.fitnessapp.domain.JourneyStage
import com.odyssey.fitnessapp.domain.TrainingCalendar
import com.odyssey.fitnessapp.ui.components.Constellation
import com.odyssey.fitnessapp.ui.components.MeanderBand
import com.odyssey.fitnessapp.ui.components.Trireme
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedIconButton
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
import com.odyssey.fitnessapp.ui.components.SectionLabel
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
    /** Consecutive weeks with a workout: the lit stars of the constellation. */
    val weekStreak: Int,
)

class WorkoutHomeViewModel(
    private val routineRepository: RoutineRepository,
    private val workouts: WorkoutRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val home: StateFlow<WorkoutHome?> = combine(
        routineRepository.observeRoutines(),
        workouts.observeHistory(),
        workouts.observeWorkoutDays(),
    ) { routines, history, days ->
        // History is newest first: the first entry per routine is its last time.
        val lastDone = mutableMapOf<String, Instant>()
        history.forEach { entry -> entry.routineId?.let { lastDone.getOrPut(it) { entry.startedAt } } }
        val cards = routines.map { RoutineCardData(it, lastDone[it.id]) }
        val nextId = RoutineRotation.next(routines.map { it.id }, lastDone)
        WorkoutHome(
            routines = cards,
            next = cards.firstOrNull { it.routine.id == nextId },
            journey = Journey(history.size),
            weekStreak = TrainingCalendar(days, workouts.today()).currentWeekStreak,
        )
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
    onOpenJourney: () -> Unit,
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<RoutineSummary?>(null) }
    val now = remember { Clock.System.now() }

    val part = remember(now) { DayPart.of(now.toLocalDateTime(TimeZone.currentSystemDefault()).hour) }
    Box(Modifier.fillMaxSize()) {
    SkyGlow(part)
    LazyColumn(
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        item(key = "header") { Header(part) }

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
                    overline = Strings.cantoAwaits(Canto.roman(h.journey.workouts + 1)),
                    title = h.next.routine.name,
                    subtitle = Strings.routineShape(h.next.routine.exerciseNames.size, h.next.routine.totalSets) +
                        " · " + Strings.lastDone(h.next.lastDone?.let { daysAgo(it, now) }),
                    detail = h.next.routine.exerciseNames.joinToString(" · "),
                    action = Strings.raiseAnchor,
                    onAction = { viewModel.start(h.next.routine.id, onOpenWorkout) },
                    ship = true,
                )
                else -> EmptyState(
                    title = Strings.noRoutinesTitle,
                    text = Strings.noRoutines,
                    actionLabel = Strings.createFirstRoutine,
                    onAction = { onEditRoutine(null) },
                )
            }
        }
        item(key = "voyage") {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                ConstellationCard(h.weekStreak, Modifier.weight(1f).fillMaxHeight())
                VoyageCard(h.journey, onOpenJourney, Modifier.weight(1f).fillMaxHeight())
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
                    isNext = inProgress == null && card.routine.id == h.next?.routine?.id,
                    onStart = { viewModel.start(card.routine.id, onOpenWorkout) },
                    onEdit = { onEditRoutine(card.routine.id) },
                    onDelete = { deleting = card.routine },
                    modifier = Modifier.animateItem(),
                )
            }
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

/**
 * Light low in the sky, by the hour: rose at dawn, bronze at noon, ember at dusk, a cold blue at
 * night. Behind the header only; the content scrolls over it.
 */
@Composable
private fun SkyGlow(part: DayPart) {
    val tint = when (part) {
        DayPart.DAWN -> Palette.Terracotta.copy(alpha = 0.30f)
        DayPart.DAY -> Palette.Bronze.copy(alpha = 0.16f)
        DayPart.DUSK -> Palette.TerracottaDeep.copy(alpha = 0.38f)
        DayPart.NIGHT -> Palette.Aegean.copy(alpha = 0.12f)
    }
    // The glow is an ellipse fitted to the canvas: anchored at the top, towards the right, it reaches
    // exactly the left edge and exactly the bottom edge, where it is already fully transparent — so
    // no side of the drawing area ever cuts it, whatever the screen's width. The stops ease the
    // falloff (no visible rim), and it fades to the tint's own transparent, not to transparent black,
    // so the edge doesn't turn grey.
    val stops = arrayOf(
        0f to tint,
        0.35f to tint.copy(alpha = tint.alpha * 0.6f),
        0.7f to tint.copy(alpha = tint.alpha * 0.18f),
        1f to tint.copy(alpha = 0f),
    )
    Canvas(Modifier.fillMaxWidth().height(280.dp)) {
        val center = Offset(size.width * 0.85f, 0f)
        val radius = center.x
        scale(scaleX = 1f, scaleY = size.height / radius, pivot = center) {
            drawCircle(Brush.radialGradient(*stops, center = center, radius = radius), radius, center)
        }
    }
}

/** The hour's epithet over the greeting, and the helmet. */
@Composable
private fun Header(part: DayPart) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = Space.lg, bottom = Space.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Strings.dayEpithet(part).uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight)
            Spacer(Modifier.height(Space.xxs))
            Text(Strings.greeting(part), style = MaterialTheme.typography.titleLarge)
        }
        HelmetMark(Modifier.size(32.dp))
    }
}

@Composable
internal fun HeroCard(
    overline: String,
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit,
    detail: String? = null,
    ship: Boolean = false,
) {
    OdysseyCard(Modifier.fillMaxWidth(), hero = true, contentPadding = PaddingValues()) {
        MeanderBand(color = Palette.Bronze.copy(alpha = 0.7f), height = 10.dp)
        // Side inset Space.md like every card, so the text lines up with the routine cards below.
        Column(Modifier.padding(start = Space.md, end = Space.md, top = Space.md, bottom = Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    overline.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (ship) Trireme(Modifier.size(width = 56.dp, height = 36.dp), oars = false)
            }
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
}

/** The week streak, as stars: one per week, the whole figure faint until earned. */
@Composable
internal fun ConstellationCard(weeks: Int, modifier: Modifier = Modifier) {
    VoyageTile(
        overline = Strings.constellation,
        title = "$weeks ${Strings.weeksUnit(weeks)}",
        text = Strings.constellationNote,
        modifier = modifier,
    ) {
        // Six stars, not eight: at half a card's width the earned ones need the room to lead.
        Constellation(lit = weeks, slots = 6, description = Strings.constellationHint, modifier = it)
    }
}

/** Where the ship is, and how far to the next island; opens the whole voyage. */
@Composable
internal fun VoyageCard(journey: Journey, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    VoyageTile(
        overline = Strings.journeyTitle,
        title = journey.current?.let { Strings.stageName(it.key) } ?: Strings.stageName(JourneyStage.TROY.key),
        text = when {
            journey.home -> Strings.journeyHome
            journey.next == null || journey.current == null -> Strings.journeyNotStarted
            else -> Strings.journeyRemaining(journey.remaining, Strings.stageName(journey.next.key))
        },
        modifier = modifier,
        onClick = onOpen,
    ) {
        Trireme(it)
    }
}

/**
 * The two cards side by side under the hero share one rhythm, so they read as a pair: a quiet
 * overline (bronze overlines belong to hero cards), a drawing of the same height across the full
 * width, the value as a heading, a short note under it (wrapping, never cut).
 */
@Composable
private fun VoyageTile(
    overline: String,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    art: @Composable (Modifier) -> Unit,
) {
    OdysseyCard(modifier, onClick = onClick) {
        SectionLabel(overline)
        Spacer(Modifier.height(Space.sm))
        art(Modifier.fillMaxWidth().height(60.dp))
        Spacer(Modifier.height(Space.sm))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Explanatory copy wraps, never ellipsizes: with large fonts the pair simply grows together.
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RoutineCard(
    card: RoutineCardData,
    daysAgo: Long?,
    canStart: Boolean,
    isNext: Boolean,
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
                if (isNext) {
                    // The routine the hero offers: named as such, so seeing it twice reads as "this one's next".
                    Text(
                        Strings.nextUp.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.BronzeLight,
                        maxLines = 1,
                    )
                }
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
                    Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
                // The row's main action: a bronze ring with a bright play glyph (the dark brown disc
                // read as disabled). A ring, not a filled disc, so the hero's button stays the screen's one
                // filled bronze; 48dp touch target, set apart from the quiet menu by Space.xs.
                Spacer(Modifier.width(Space.xs))
                OutlinedIconButton(
                    onClick = onStart,
                    border = BorderStroke(1.5.dp, Palette.Bronze),
                    colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = Palette.BronzeLight),
                    modifier = Modifier.size(48.dp),
                ) { Icon(AppIcons.Play, contentDescription = "${Strings.start} ${routine.name}") }
                Spacer(Modifier.width(Space.xxs))
            }
        }
    }
}
