package com.odyssey.fitnessapp.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.LoggedSet
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutExercise
import com.odyssey.fitnessapp.data.timer.RestTimerState
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.SuggestionType
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.Clepsydra
import com.odyssey.fitnessapp.ui.components.LaurelWreath
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrefetchImages
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.clock
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.platform.RequestNotificationPermission
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

/** Digits that don't shift as they change (timers, weights). */
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
    viewModel: ActiveWorkoutViewModel,
    pickedExerciseId: String?,
    onPickedExerciseConsumed: () -> Unit,
    onPickExercise: () -> Unit,
    /** The exercise's how-to, shown over the workout (a bottom sheet). */
    exerciseInfo: @Composable (exerciseId: String, onDismiss: () -> Unit) -> Unit,
    /** Pictures of these exercises, downloaded ahead so the info works without signal. */
    mediaUrls: suspend (Collection<String>) -> List<String>,
    /** The workout was finished and kept: show its summary. */
    onFinished: (sessionId: String) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val contexts by viewModel.contexts.collectAsStateWithLifecycle()
    val inputs by viewModel.inputs.collectAsStateWithLifecycle()
    val exit by viewModel.exit.collectAsStateWithLifecycle()

    RequestNotificationPermission()

    LaunchedEffect(exit) {
        when (val e = exit) {
            is WorkoutExit.Finished -> onFinished(e.sessionId)
            WorkoutExit.Closed -> onClose()
            null -> Unit
        }
    }

    val workout = when (val s = state) {
        ActiveWorkoutState.Loading -> {
            Loading()
            return
        }
        ActiveWorkoutState.None -> {
            // Finishing: wait for the summary; otherwise nothing is in progress any more.
            if (!viewModel.leaving) LaunchedEffect(Unit) { onClose() }
            return
        }
        is ActiveWorkoutState.Active -> s.workout
    }

    LaunchedEffect(pickedExerciseId) {
        if (pickedExerciseId != null) {
            viewModel.addExercise(workout.id, pickedExerciseId)
            onPickedExerciseConsumed()
        }
    }

    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmEmptyFinish by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LoggedSet?>(null) }
    var infoFor by rememberSaveable { mutableStateOf<String?>(null) }

    val exerciseIds = workout.exercises.map { it.exerciseId }
    val prefetch by produceState(emptyList<String>(), exerciseIds) { value = mediaUrls(exerciseIds) }
    PrefetchImages(prefetch)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onClose) },
                title = {
                    Column {
                        Text(workout.routineName ?: Strings.freeWorkout, style = MaterialTheme.typography.titleMedium)
                        ElapsedTime(workout)
                    }
                },
                actions = {
                    Button(onClick = {
                        if (workout.exercises.all { it.sets.isEmpty() }) confirmEmptyFinish = true
                        else viewModel.finish(workout.id)
                    }) { Text(Strings.finish) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(Strings.discardWorkout, color = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDiscard = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            timer?.let {
                RestTimerBar(
                    state = it,
                    showPermissionHint = !viewModel.canAlertOnTime,
                    onAdjust = viewModel::adjustRest,
                    onSkip = viewModel::skipRest,
                    onAllow = viewModel::requestOnTimeAlerts,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            if (workout.exercises.isEmpty()) {
                item {
                    EmptyState(
                        title = Strings.freeWorkout,
                        text = Strings.emptyWorkout,
                        actionLabel = Strings.addExercise,
                        onAction = onPickExercise,
                    )
                }
            } else {
                item(key = "overview") { WorkoutOverview(workout) }
            }
            items(workout.exercises, key = { it.exerciseId }) { exercise ->
                ExerciseCard(
                    exercise = exercise,
                    supersetLabel = supersetLabel(workout, exercise),
                    unit = unit,
                    context = contexts[exercise.exerciseId],
                    input = inputs[exercise.exerciseId] ?: viewModel.defaultInput(exercise),
                    onInputChange = { viewModel.onInputChange(exercise.exerciseId, it) },
                    onLog = { viewModel.logSet(workout, exercise) },
                    onSetClick = { editing = it },
                    onRemove = { viewModel.removeExercise(workout.id, exercise.exerciseId) },
                    onInfo = { infoFor = exercise.exerciseId },
                    modifier = Modifier.animateItem(),
                )
            }
            if (workout.exercises.isNotEmpty()) {
                item(key = "add") {
                    SecondaryButton(
                        Strings.addExercise,
                        onPickExercise,
                        icon = AppIcons.Add,
                        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs),
                    )
                }
            }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = Strings.discardTitle,
            text = Strings.discardText,
            confirmLabel = Strings.discardWorkout,
            onConfirm = { confirmDiscard = false; viewModel.discard(workout.id) },
            onDismiss = { confirmDiscard = false },
        )
    }
    if (confirmEmptyFinish) {
        ConfirmDialog(
            title = Strings.finishEmptyTitle,
            text = Strings.finishEmptyText,
            confirmLabel = Strings.finish,
            onConfirm = { confirmEmptyFinish = false; viewModel.finish(workout.id) },
            onDismiss = { confirmEmptyFinish = false },
        )
    }
    infoFor?.let { id -> exerciseInfo(id) { infoFor = null } }
    editing?.let { set ->
        EditSetDialog(
            set = set,
            unit = unit,
            onSave = { input -> viewModel.updateSet(set, input) },
            onDelete = { viewModel.deleteSet(set); editing = null },
            onDismiss = { editing = null },
        )
    }
}

/** "Superset A" for exercises grouped in the routine; letters follow the order on screen. */
private fun supersetLabel(workout: Workout, exercise: WorkoutExercise): String? {
    val group = exercise.target?.supersetGroup ?: return null
    val groups = workout.exercises.mapNotNull { it.target?.supersetGroup }.distinct()
    return "${Strings.superset} ${'A' + groups.indexOf(group)}"
}

@Composable
private fun ElapsedTime(workout: Workout) {
    val elapsed by produceState(Clock.System.now() - workout.startedAt, workout.startedAt) {
        while (true) {
            value = Clock.System.now() - workout.startedAt
            delay(1_000)
        }
    }
    Text(
        elapsed.clock(),
        style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * Where the workout stands, in one line: working sets done against the routine's plan (a bronze
 * bar filling up), or just the count in a free workout.
 */
@Composable
private fun WorkoutOverview(workout: Workout) {
    val done = workout.exercises.sumOf { e -> e.sets.count { !it.warmup } }
    val planned = workout.exercises.sumOf { it.target?.targetSets ?: 0 }
    val exercisesStarted = workout.exercises.count { e -> e.sets.any { !it.warmup } }
    Column(Modifier.fillMaxWidth().padding(bottom = Space.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Strings.workoutProgress(exercisesStarted, workout.exercises.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (planned > 0) "$done / $planned ${Strings.workingSetsLabel.lowercase()}" else Strings.plural(done, "serie", "serii"),
                style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (planned > 0) {
            val progress by animateFloatAsState(
                (done.toFloat() / planned).coerceIn(0f, 1f),
                tween(Motion.SLOW, easing = Motion.Settle),
                label = "workout-progress",
            )
            LinearProgressIndicator(
                progress = { progress },
                trackColor = Palette.Rope,
                drawStopIndicator = {},
                gapSize = 0.dp,
                strokeCap = StrokeCap.Round,
                modifier = Modifier.fillMaxWidth().padding(top = Space.xs).height(4.dp),
            )
        }
    }
}

@Composable
private fun ExerciseCard(
    exercise: WorkoutExercise,
    supersetLabel: String?,
    unit: WeightUnit,
    context: ExerciseContext?,
    input: SetInput,
    onInputChange: (SetInput) -> Unit,
    onLog: () -> Unit,
    onSetClick: (LoggedSet) -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()

    // The set that beats every earlier workout (best estimated 1RM), if one does.
    val recordSetId = remember(exercise.sets, context?.bestBeforeMilli) {
        val bar = context?.bestBeforeMilli ?: return@remember null
        exercise.sets.filter { !it.warmup && it.weightMilli > 0 }
            .maxByOrNull { Progression.epleyMilli(it.weightMilli, it.reps) }
            ?.takeIf { Progression.epleyMilli(it.weightMilli, it.reps) > bar }
            ?.id
    }
    // Celebrate a record when it happens, not when the screen is reopened on one.
    var celebrated by remember { mutableStateOf(recordSetId) }
    LaunchedEffect(recordSetId) {
        if (recordSetId != null && recordSetId != celebrated) haptics.celebrate()
        celebrated = recordSetId
    }

    OdysseyCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.md, end = Space.xs, top = Space.xxs, bottom = Space.md)) {
        Column(Modifier.animateContentSize(tween(Motion.MEDIUM, easing = Motion.Settle))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val info = listOfNotNull(
                    exercise.target?.let { Strings.target(it.targetSets, it.repsMin, it.targetReps) },
                    exercise.target?.let { Strings.restLabel(it.restSeconds) },
                    supersetLabel,
                )
                ExerciseTitle(
                    name = exercise.name,
                    onInfo = onInfo,
                    subtitle = info.takeIf { it.isNotEmpty() }?.joinToString(" · "),
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(Strings.removeExercise) }, onClick = { menu = false; onRemove() })
                    }
                }
            }

            Column(Modifier.padding(end = Space.xs)) {
                PreviousPerformance(context, unit)
                SetsAgainstRecommendation(exercise)

                if (exercise.sets.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(top = Space.sm, bottom = Space.xxs), color = Odyssey.hairline)
                    exercise.sets.forEach { set ->
                        SetRow(set, unit, record = set.id == recordSetId, onClick = { onSetClick(set) })
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    modifier = Modifier.padding(top = Space.sm),
                ) {
                    OutlinedTextField(
                        value = input.weight,
                        onValueChange = { onInputChange(input.copy(weight = it.take(8))) },
                        label = { Text(unit.label) },
                        singleLine = true,
                        isError = input.error == Strings.weightInvalid,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = input.reps,
                        onValueChange = { text -> onInputChange(input.copy(reps = text.filter(Char::isDigit).take(4))) },
                        label = { Text(Strings.reps) },
                        singleLine = true,
                        isError = input.error == Strings.repsInvalid,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = input.warmup,
                        onClick = {
                            haptics.tick()
                            onInputChange(input.copy(warmup = !input.warmup))
                        },
                        label = { Text(Strings.warmupShort) },
                    )
                    FilledIconButton(
                        onClick = {
                            // The set is in: the keyboard would only hide the next exercise and the timer.
                            focus.clearFocus()
                            haptics.confirm()
                            onLog()
                        },
                        modifier = Modifier.size(48.dp),
                    ) { Icon(AppIcons.Check, contentDescription = Strings.logSet) }
                }
                input.error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = Space.xxs),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviousPerformance(context: ExerciseContext?, unit: WeightUnit) {
    if (context == null) return
    val last = context.last
    Text(
        if (last == null) Strings.firstTime else "${Strings.lastTime} (${last.startedAt.shortDate()}): ${formatSets(last.sets, unit)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Space.xxs),
    )
    val suggestion = context.suggestion ?: return
    if (suggestion.type == SuggestionType.NO_HISTORY) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.padding(top = Space.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.xxs),
        ) {
            Icon(
                AppIcons.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(Space.xs))
            Text(
                "${Strings.suggestion(suggestion)}: " +
                    "${suggestion.weightHundredths?.let { formatHundredths(it) + " " + unit.label } ?: ""} × ${suggestion.reps}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/**
 * Working sets done against the recommended range for this kind of exercise: neutral until the
 * range is reached, then bronze; ochre past its top.
 */
@Composable
private fun SetsAgainstRecommendation(exercise: WorkoutExercise) {
    val recommendation = TrainingGuidance.recommendation(exercise.profile) ?: return
    val done = exercise.sets.count { !it.warmup }
    val color = when {
        done > recommendation.setsMax -> Odyssey.warning
        recommendation.setsInRange(done) -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        "${Strings.setsProgress(done, recommendation)} · ${Strings.range(recommendation.repsMin, recommendation.repsMax)}" +
            if (recommendation.holdSeconds) " s" else " rep.",
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier.padding(top = Space.xs),
    )
}

/**
 * A logged set: its number in a disc (ochre "Î" for a warm-up, a filled bronze disc for a record),
 * weight × reps, and the provisional 1RM — or the record mark.
 */
@Composable
private fun SetRow(set: LoggedSet, unit: WeightUnit, record: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Space.xs),
    ) {
        val (disc, ink, edge) = when {
            record -> Triple(Palette.Bronze, Palette.BronzeInk, Palette.Bronze)
            set.warmup -> Triple(Odyssey.warningContainer, Odyssey.warning, Odyssey.warningContainer)
            else -> Triple(Palette.Hull, MaterialTheme.colorScheme.onSurface, Palette.Stone)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(28.dp).background(disc, CircleShape).border(BorderStroke(1.dp, edge), CircleShape),
        ) {
            Text(
                if (set.warmup) Strings.warmupShort else set.setNumber.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = ink,
            )
        }
        Spacer(Modifier.width(Space.sm))
        Text(
            "${unit.format(set.weightMilli)} × ${set.reps}",
            style = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
            modifier = Modifier.weight(1f),
        )
        if (record) {
            // Kleos: the glory of a record, crowned with laurel.
            LaurelWreath(Modifier.size(width = 20.dp, height = 18.dp), color = Palette.BronzeLight, description = Strings.kleosMeaning)
            Spacer(Modifier.width(Space.xxs))
            Text(
                Strings.kleos.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = Palette.BronzeLight,
            )
        } else if (!set.warmup && set.weightMilli > 0) {
            // Provisional, computed here; the synced personal records are the server's numbers.
            Text(
                "1RM ≈ ${unit.format(Progression.epleyMilli(set.weightMilli, set.reps), withUnit = false)}",
                style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The rest countdown, docked at the bottom: a clepsydra — water running from the upper bowl to the
 * lower as the rest passes — beside the time, and the adjustments. Vibrates when the rest is over (the system alarm rings too, if the app is
 * in the background).
 */
@Composable
private fun RestTimerBar(
    state: RestTimerState,
    showPermissionHint: Boolean,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    onAllow: () -> Unit,
) {
    val haptics = rememberHaptics()
    val remaining by produceState(state.endsAt - Clock.System.now(), state) {
        while (true) {
            value = state.endsAt - Clock.System.now()
            delay(200.milliseconds)
        }
    }
    val remainingSeconds = remaining.inWholeMilliseconds.coerceAtLeast(0).let { (it + 999) / 1000 }.toInt()
    val over = remainingSeconds == 0
    LaunchedEffect(state, over) { if (over) haptics.celebrate() }
    val fraction by animateFloatAsState(
        (remaining.inWholeMilliseconds.toFloat() / (state.totalSeconds * 1000f)).coerceIn(0f, 1f),
        tween(200),
        label = "rest",
    )

    Surface(color = Palette.Hull) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = Odyssey.hairline)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = Space.md, end = Space.xs, top = Space.sm, bottom = Space.sm),
            ) {
                Clepsydra(
                    fraction = fraction,
                    running = !over,
                    description = "${Strings.clepsydra}: ${Strings.formatSeconds(remainingSeconds)}",
                    modifier = Modifier.size(width = 40.dp, height = 56.dp),
                )
                Spacer(Modifier.width(Space.sm))
                Column(Modifier.weight(1f)) {
                    Text(
                        Strings.formatSeconds(remainingSeconds),
                        style = MaterialTheme.typography.titleLarge.merge(TabularNumbers),
                        color = if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    // Over: say so; running: what the rest is for.
                    Text(
                        if (over) Strings.restOver else state.exerciseName,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { haptics.tick(); onAdjust(-15) }) { Text("−15", style = MaterialTheme.typography.labelLarge.merge(TabularNumbers)) }
                TextButton(onClick = { haptics.tick(); onAdjust(15) }) { Text("+15", style = MaterialTheme.typography.labelLarge.merge(TabularNumbers)) }
                TextButton(onClick = onSkip) { Text(if (over) Strings.done else Strings.skip) }
            }
            if (showPermissionHint) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = Space.md, end = Space.xs, bottom = Space.xs),
                ) {
                    Text(
                        Strings.alarmPermissionHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onAllow) { Text(Strings.allow) }
                }
            }
        }
    }
}

@Composable
private fun EditSetDialog(
    set: LoggedSet,
    unit: WeightUnit,
    onSave: suspend (SetInput) -> String?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember(set.id) {
        mutableStateOf(SetInput(unit.format(set.weightMilli, withUnit = false), set.reps.toString(), set.warmup))
    }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.editSet) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                OutlinedTextField(
                    value = input.weight,
                    onValueChange = { input = input.copy(weight = it.take(8), error = null) },
                    label = { Text(unit.label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = input.reps,
                    onValueChange = { text -> input = input.copy(reps = text.filter(Char::isDigit).take(4), error = null) },
                    label = { Text(Strings.reps) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FilterChip(
                    selected = input.warmup,
                    onClick = { input = input.copy(warmup = !input.warmup) },
                    label = { Text(Strings.warmup) },
                )
                input.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val error = onSave(input)
                    if (error == null) onDismiss() else input = input.copy(error = error)
                }
            }) { Text(Strings.save) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
            }
        },
    )
}
