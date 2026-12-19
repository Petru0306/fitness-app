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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrefetchImages
import com.odyssey.fitnessapp.ui.components.RirBubble
import com.odyssey.fitnessapp.ui.components.RirPicker
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.UndoSnackbar
import com.odyssey.fitnessapp.ui.components.clock
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.platform.RequestNotificationPermission
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds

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
    // The card the user last touched or logged on. Its ✓ is the screen's one primary action while
    // it still needs sets; otherwise the first exercise that does (none once the plan is done —
    // then "Termină" is the action that matters).
    var workingOn by rememberSaveable { mutableStateOf<String?>(null) }
    // The exercise whose reps are being typed: the RIR row sits on the keyboard meanwhile.
    var typingRepsOf by remember { mutableStateOf<String?>(null) }
    // Where the last set went in: that card asks how hard it was, if it wasn't said.
    var lastLoggedOn by rememberSaveable { mutableStateOf<String?>(null) }
    val current = workout.exercises.firstOrNull { it.exerciseId == workingOn && it.needsSets() }?.exerciseId
        ?: workout.exercises.firstOrNull { it.needsSets() }?.exerciseId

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
            val typing = workout.exercises.firstOrNull { it.exerciseId == typingRepsOf }
            val typed = typing?.let { inputs[it.exerciseId] ?: viewModel.defaultInput(it) }
            if (typing != null && typed != null && !typed.warmup) {
                RirBar(typed.rir) { rir -> viewModel.onInputChange(typing.exerciseId, typed.copy(rir = rir)) }
            } else timer?.let {
                RestTimerBar(
                    state = it,
                    showPermissionHint = !viewModel.canAlertOnTime,
                    onAdjust = viewModel::adjustRest,
                    onSkip = viewModel::skipRest,
                    onAllow = viewModel::requestOnTimeAlerts,
                )
            }
        },
        // Above the rest timer, whose controls stay free.
        snackbarHost = { UndoSnackbar(viewModel.undo) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            // The bottom bar may already stand on the keyboard: only the rest of its height is added.
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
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
                    current = exercise.exerciseId == current,
                    onEngage = { workingOn = exercise.exerciseId },
                    askRir = exercise.exerciseId == lastLoggedOn,
                    onRate = viewModel::rateSet,
                    onTypingReps = { typing ->
                        if (typing) typingRepsOf = exercise.exerciseId
                        else if (typingRepsOf == exercise.exerciseId) typingRepsOf = null
                    },
                    onInputChange = { viewModel.onInputChange(exercise.exerciseId, it) },
                    onLog = { warmup ->
                        workingOn = nextAfterLogging(workout, exercise, warmup)
                        lastLoggedOn = exercise.exerciseId
                        viewModel.logSet(workout, exercise)
                    },
                    onSetClick = { editing = it },
                    onRemove = { viewModel.removeExercise(workout.id, exercise) },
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
            confirmLabel = Strings.discardConfirm,
            dismissLabel = Strings.discardDismiss,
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

private fun WorkoutExercise.workingSets() = sets.count { !it.warmup }

/** The routine's sets; without a plan, the low end of the guideline for this kind of exercise. */
private fun WorkoutExercise.plannedSets() = target?.targetSets ?: TrainingGuidance.recommendation(profile)?.setsMin ?: 1

private fun WorkoutExercise.needsSets() = workingSets() < plannedSets()

/**
 * Which card leads after a set is logged on [exercise]: the same one — or, in a superset, the next
 * member that still needs sets (the set just logged already counted), since that's where the user
 * goes next.
 */
private fun nextAfterLogging(workout: Workout, exercise: WorkoutExercise, warmup: Boolean): String {
    val group = exercise.target?.supersetGroup ?: return exercise.exerciseId
    val members = workout.exercises.filter { it.target?.supersetGroup == group }
    val at = members.indexOfFirst { it.exerciseId == exercise.exerciseId }
    return (1..members.size).map { members[(at + it) % members.size] }
        .firstOrNull { m ->
            val justLogged = if (m.exerciseId == exercise.exerciseId && !warmup) 1 else 0
            m.workingSets() + justLogged < m.plannedSets()
        }?.exerciseId ?: exercise.exerciseId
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
    /** This card's ✓ is the screen's primary action (filled bronze); the others are outlined. */
    current: Boolean,
    /** The user started working on this card (focused one of its fields). */
    onEngage: () -> Unit,
    /** Ask under the sets how hard the last one was, while it has no answer. */
    askRir: Boolean,
    onRate: (LoggedSet, Int?) -> Unit,
    onTypingReps: (Boolean) -> Unit,
    onInputChange: (SetInput) -> Unit,
    onLog: (warmup: Boolean) -> Unit,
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
                ExerciseTitle(
                    name = exercise.name,
                    onInfo = onInfo,
                    subtitle = supersetLabel,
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
                // One hierarchy under the name: where this exercise stands (the line that matters),
                // then last time, quieter, then the suggestion chip.
                SetsProgress(exercise)
                PreviousPerformance(context, unit)

                if (exercise.sets.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(top = Space.sm, bottom = Space.xxs), color = Odyssey.hairline)
                    exercise.sets.forEach { set ->
                        SetRow(set, unit, record = set.id == recordSetId, onClick = { onSetClick(set) })
                    }
                    // Most sets are logged with the prefilled values, without the keyboard (and its RIR
                    // row) ever opening: one tap here answers. Optional — the next set moves on.
                    exercise.sets.last().takeIf { askRir && !it.warmup && it.rir == null }?.let { last ->
                        FieldCaption(Strings.rirQuestion, Modifier.padding(top = Space.xs))
                        RirPicker(selected = null, onSelect = { onRate(last, it) })
                    }
                }

                // Captions always above, never inside: an empty field and a filled one look the same,
                // so every row lines up. Columns mirror the input row below.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    modifier = Modifier.padding(top = Space.sm, bottom = Space.xxs),
                ) {
                    FieldCaption(unit.label, Modifier.weight(1f))
                    FieldCaption(Strings.reps, Modifier.weight(1f))
                    Box(Modifier.width(WarmupToggleWidth), contentAlignment = Alignment.Center) {
                        // A touch wider than its 48dp column; it spills evenly into the gaps beside it.
                        FieldCaption(
                            Strings.warmup,
                            Modifier.wrapContentWidth(unbounded = true).clearAndSetSemantics {},
                        )
                    }
                    Spacer(Modifier.width(48.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    modifier = Modifier.onFocusChanged { if (it.hasFocus) onEngage() },
                ) {
                    OutlinedTextField(
                        value = input.weight,
                        onValueChange = { onInputChange(input.copy(weight = it.take(8))) },
                        singleLine = true,
                        isError = input.error == Strings.weightInvalid,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f).semantics { contentDescription = Strings.weightField(unit.label) },
                    )
                    Box(Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = input.reps,
                            onValueChange = { text -> onInputChange(input.copy(reps = text.filter(Char::isDigit).take(4))) },
                            singleLine = true,
                            isError = input.error == Strings.repsInvalid,
                            textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                            modifier = Modifier.fillMaxWidth()
                                .onFocusChanged { onTypingReps(it.isFocused) }
                                .semantics { contentDescription = Strings.repsField },
                        )
                        // The chosen RIR sits on the field, at its end.
                        input.rir?.takeUnless { input.warmup }?.let {
                            RirBubble(it, Modifier.align(Alignment.CenterEnd).padding(end = Space.xs))
                        }
                    }
                    WarmupToggle(
                        checked = input.warmup,
                        onToggle = {
                            haptics.tick()
                            onEngage()
                            onInputChange(input.copy(warmup = !input.warmup))
                        },
                    )
                    val logSet = {
                        // The set is in: the keyboard would only hide the next exercise and the timer.
                        focus.clearFocus()
                        haptics.confirm()
                        onLog(input.warmup)
                    }
                    // Same size and target either way; only the card being worked on gets the filled
                    // bronze, so the screen has one primary action, not one per card.
                    if (current) {
                        FilledIconButton(onClick = logSet, modifier = Modifier.size(48.dp)) {
                            Icon(AppIcons.Check, contentDescription = Strings.logSet)
                        }
                    } else {
                        OutlinedIconButton(
                            onClick = logSet,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.size(48.dp),
                        ) { Icon(AppIcons.Check, contentDescription = Strings.logSet, tint = MaterialTheme.colorScheme.primary) }
                    }
                }
                when {
                    input.error != null -> Text(
                        input.error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = Space.xxs),
                    )
                    // Said in words once switched on, so the flame never has to be guessed.
                    input.warmup -> Text(
                        Strings.warmupHint,
                        color = Odyssey.warning,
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
 * The card's one progress line. Two different numbers used to sit apart and seemed to disagree:
 * the routine's plan ("3 × 6–8", the user's own choice) and the general guideline for this kind of
 * exercise ("3–5 × 5–8", from [TrainingGuidance]). With a plan, the line follows the plan — the
 * guideline stays in the ⓘ sheet. Without one (free workout, exercise added on the spot), it follows
 * the guideline and says "recomandat". Marble while sets remain, bronze once the plan (or the
 * guideline's low end) is reached, ochre past the guideline's top.
 */
@Composable
private fun SetsProgress(exercise: WorkoutExercise) {
    val recommendation = TrainingGuidance.recommendation(exercise.profile)
    val target = exercise.target
    val done = exercise.workingSets()
    val seconds = recommendation?.holdSeconds == true
    val text = when {
        target != null -> Strings.setsAgainstPlan(done, target.targetSets, target.repsMin, target.targetReps, seconds, target.restSeconds)
        recommendation != null -> Strings.setsAgainstRecommendation(done, recommendation)
        else -> return
    }
    val tooMany = recommendation != null && done > maxOf(recommendation.setsMax, target?.targetSets ?: 0)
    val color = when {
        tooMany -> Odyssey.warning
        !exercise.needsSets() -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    // Body size at medium weight: readable at arm's length, a clear step below the exercise name.
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers),
        fontWeight = FontWeight.Medium,
        color = color,
    )
}

private val WarmupToggleWidth = 48.dp

/**
 * Marks the next set as a warm-up: a flame in a box shaped like the fields beside it (48dp wide,
 * as tall as they are). Off: outlined, grey flame. On: ochre fill and flame — the colour warm-ups
 * have in the list of sets — with the hint under the row.
 */
@Composable
private fun WarmupToggle(checked: Boolean, onToggle: () -> Unit) {
    WarmupFlame(
        checked,
        Modifier
            .clip(OutlinedTextFieldDefaults.shape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
            .semantics { contentDescription = Strings.warmupSet },
    )
}

/** The look of the warm-up toggle, without the touch handling (the edit dialog makes its whole row the toggle). */
@Composable
private fun WarmupFlame(checked: Boolean, modifier: Modifier = Modifier) {
    val shape = OutlinedTextFieldDefaults.shape
    val ink = if (checked) Odyssey.warning else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = WarmupToggleWidth, height = OutlinedTextFieldDefaults.MinHeight)
            .clip(shape)
            .background(if (checked) Odyssey.warningContainer else Color.Transparent)
            .border(1.dp, if (checked) Odyssey.warning else MaterialTheme.colorScheme.outline, shape),
    ) {
        Icon(AppIcons.Flame, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

/**
 * A logged set: its number in a disc (an ochre flame for a warm-up, a filled bronze disc for a record),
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
            if (set.warmup) {
                Icon(AppIcons.Flame, contentDescription = Strings.warmupSet, tint = ink, modifier = Modifier.size(16.dp))
            } else {
                Text(set.setNumber.toString(), style = MaterialTheme.typography.labelMedium, color = ink)
            }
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
                "${Strings.estimatedOneRm} ${unit.formatDerived(Progression.epleyMilli(set.weightMilli, set.reps), withUnit = false)}",
                style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        set.rir?.let {
            Spacer(Modifier.width(Space.xs))
            RirBubble(it)
        }
    }
}

/** The row of RIR bubbles standing on the keyboard while the reps are typed; it replaces the rest timer meanwhile. */
@Composable
private fun RirBar(selected: Int?, onSelect: (Int?) -> Unit) {
    Surface(color = Palette.Hull) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            HorizontalDivider(color = Odyssey.hairline)
            FieldCaption(Strings.rirQuestion, Modifier.padding(start = Space.md, end = Space.md, top = Space.xs))
            RirPicker(selected, onSelect, Modifier.padding(horizontal = Space.xs))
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
            // The bar's top edge is the rest left: a bronze line shrinking along the hairline.
            LinearProgressIndicator(
                progress = { fraction },
                trackColor = Odyssey.hairline,
                drawStopIndicator = {},
                gapSize = 0.dp,
                modifier = Modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = Strings.restRemaining },
            )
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
                // At least 48 × 48 each, and named for screen readers ("−15" alone says little).
                val target = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                TextButton(
                    onClick = { haptics.tick(); onAdjust(-15) },
                    modifier = target.semantics { contentDescription = Strings.restShorter },
                ) { Text("−15", style = MaterialTheme.typography.labelLarge.merge(TabularNumbers)) }
                TextButton(
                    onClick = { haptics.tick(); onAdjust(15) },
                    modifier = target.semantics { contentDescription = Strings.restLonger },
                ) { Text("+15", style = MaterialTheme.typography.labelLarge.merge(TabularNumbers)) }
                TextButton(onClick = onSkip, modifier = target) { Text(if (over) Strings.done else Strings.skip) }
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
        mutableStateOf(SetInput(unit.format(set.weightMilli, withUnit = false), set.reps.toString(), set.warmup, rir = set.rir))
    }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.editSet) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Column {
                    FieldCaption(Strings.weightIn(unit.label), Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = input.weight,
                        onValueChange = { input = input.copy(weight = it.take(8), error = null) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.weightField(unit.label) },
                    )
                }
                Column {
                    FieldCaption(Strings.repsField, Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = input.reps,
                        onValueChange = { text -> input = input.copy(reps = text.filter(Char::isDigit).take(4), error = null) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.repsField },
                    )
                }
                // The same flame box as beside the set fields; here the whole row (box + word) is the switch.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Space.xxs)
                        .toggleable(
                            value = input.warmup,
                            role = Role.Switch,
                            onValueChange = { input = input.copy(warmup = it) },
                        ),
                ) {
                    WarmupFlame(input.warmup)
                    Text(
                        Strings.warmup,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (input.warmup) Odyssey.warning else MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (!input.warmup) {
                    Column {
                        FieldCaption(Strings.rirQuestion)
                        RirPicker(input.rir, { input = input.copy(rir = it) })
                    }
                }
                input.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            EditDialogButtons(
                onSave = {
                    scope.launch {
                        val error = onSave(input)
                        if (error == null) onDismiss() else input = input.copy(error = error)
                    }
                },
                onDismiss = onDismiss,
                onDelete = onDelete,
            )
        },
    )
}
