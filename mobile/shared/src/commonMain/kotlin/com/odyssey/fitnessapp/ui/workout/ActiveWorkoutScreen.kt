package com.odyssey.fitnessapp.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.odyssey.fitnessapp.domain.MuscleLoad
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.ui.components.MuscleSheet
import com.odyssey.fitnessapp.ui.components.WarriorPair
import com.odyssey.fitnessapp.domain.Progression
import com.odyssey.fitnessapp.domain.Rir
import com.odyssey.fitnessapp.domain.SetPlanner
import com.odyssey.fitnessapp.domain.SetTarget
import com.odyssey.fitnessapp.domain.TrainingFocus
import com.odyssey.fitnessapp.domain.TrainingGuidance
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.domain.formatHundredths
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.Clepsydra
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseThumbnail
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.LaurelWreath
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrefetchImages
import com.odyssey.fitnessapp.ui.components.RirBubble
import com.odyssey.fitnessapp.ui.components.RirPicker
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.UndoSnackbar
import com.odyssey.fitnessapp.ui.components.clock
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.components.rirColor
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.platform.RequestNotificationPermission
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    /** Where a picture of the library is on the server. */
    thumbnailUrl: (path: String) -> String,
    /** The workout was finished and kept: show its summary. */
    onFinished: (sessionId: String) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val contexts by viewModel.contexts.collectAsStateWithLifecycle()
    val inputs by viewModel.inputs.collectAsStateWithLifecycle()
    val training by viewModel.training.collectAsStateWithLifecycle()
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
    // The effort bubble was tapped: the same RIR row, without the keyboard.
    var ratingOf by remember { mutableStateOf<String?>(null) }
    // Cards the user folded or opened; the rest are open once started or next in line.
    var unfolded by rememberSaveable { mutableStateOf(mapOf<String, Boolean>()) }
    var showMuscles by rememberSaveable { mutableStateOf(false) }
    val muscles = remember(workout.exercises) { workout.muscleLoad() }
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
            val rating = workout.exercises.firstOrNull { it.exerciseId == (typingRepsOf ?: ratingOf) }
            val typed = rating?.let { inputs[it.exerciseId] ?: SetInput() }
            if (rating != null && typed != null && !typed.warmup && rating.hasEffort()) {
                RirBar(typed.rir) { rir ->
                    viewModel.onInputChange(rating.exerciseId, typed.copy(rir = rir))
                    ratingOf = null
                }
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
                item(key = "overview") { WorkoutOverview(workout, muscles, training?.sex, onMuscles = { showMuscles = true }) }
            }
            items(workout.exercises, key = { it.exerciseId }) { exercise ->
                val id = exercise.exerciseId
                val context = contexts[id]
                ExerciseCard(
                    exercise = exercise,
                    supersetLabel = supersetLabel(workout, exercise),
                    unit = unit,
                    context = context,
                    targets = remember(exercise, context, training, unit) { viewModel.targets(exercise, context, training, unit) },
                    topSet = remember(exercise, context, training, unit) { viewModel.hasTopSet(exercise) },
                    trainingFor = training?.focus,
                    thumbnail = exercise.thumbnail?.let(thumbnailUrl),
                    input = inputs[id] ?: SetInput(),
                    current = id == current,
                    expanded = unfolded[id] ?: (id == current || exercise.sets.isNotEmpty()),
                    onExpand = { unfolded = unfolded + (id to it) },
                    onEngage = { workingOn = id },
                    askRir = id == lastLoggedOn,
                    onRate = { set, rir -> viewModel.rateSet(exercise, set, rir) },
                    onTypingReps = { typing ->
                        if (typing) {
                            typingRepsOf = id
                            ratingOf = null
                        } else if (typingRepsOf == id) typingRepsOf = null
                    },
                    onChooseRir = { ratingOf = if (ratingOf == id) null else id },
                    onInputChange = { viewModel.onInputChange(id, it) },
                    onLog = { warmup ->
                        val next = nextAfterLogging(workout, exercise, warmup)
                        workingOn = next
                        unfolded = unfolded - next
                        lastLoggedOn = id
                        ratingOf = null
                        viewModel.logSet(workout, exercise)
                    },
                    onSetClick = { editing = it },
                    onRemove = { viewModel.removeExercise(workout.id, exercise) },
                    onInfo = { infoFor = id },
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
    if (showMuscles) MuscleSheet(muscles, training?.sex, onDismiss = { showMuscles = false })
    infoFor?.let { id -> exerciseInfo(id) { infoFor = null } }
    editing?.let { set ->
        EditSetDialog(
            set = set,
            unit = unit,
            held = workout.exercises.any { e -> e.held && e.sets.any { it.id == set.id } },
            onSave = { input -> viewModel.updateSet(set, input) },
            onDelete = { viewModel.deleteSet(set); editing = null },
            onDismiss = { editing = null },
        )
    }
}

/** Reps in reserve make sense: not for holds and cardio. */
private fun WorkoutExercise.hasEffort() = !held && TrainingGuidance.recommendation(profile) != null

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
 * bar filling up), or just the count in a free workout. The small warrior beside it colours as the
 * muscles work, and opens the full picture.
 */
@Composable
private fun WorkoutOverview(workout: Workout, muscles: MuscleLoad, sex: Sex?, onMuscles: () -> Unit) {
    val done = workout.exercises.sumOf { e -> e.sets.count { !it.warmup } }
    val planned = workout.exercises.sumOf { it.target?.targetSets ?: 0 }
    val exercisesStarted = workout.exercises.count { e -> e.sets.any { !it.warmup } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Column(Modifier.weight(1f).padding(bottom = Space.xxs)) {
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
        WarriorPair(
            muscles, MuscleLoad.Scale.WORKOUT, sex,
            Modifier
                .clip(RoundedCornerShape(Radius.sm))
                .clickable(role = Role.Button, onClick = onMuscles)
                .size(48.dp),
            description = Strings.musclesSoFar,
        )
    }
}

private val DiscSize = 28.dp
private val EffortWidth = 40.dp
private val CheckWidth = 48.dp

/**
 * One exercise: picture, name and up to three muscles, then one row per set —
 * number · weight · reps · RIR · ✓. Sets done are plain; the next one has fields whose empty state
 * shows the target (✓ alone logs it); the ones after it show theirs dimmed. What was done last time
 * stands small under each. The reasons are one tap away; a card not started yet stays folded.
 */
@Composable
private fun ExerciseCard(
    exercise: WorkoutExercise,
    supersetLabel: String?,
    unit: WeightUnit,
    context: ExerciseContext?,
    /** What the sets still to do aim for, the next one first. */
    targets: List<SetTarget>,
    /** The first set is the heavy one, the rest are lighter on purpose. */
    topSet: Boolean,
    trainingFor: TrainingFocus?,
    thumbnail: String?,
    input: SetInput,
    /** This card's ✓ is the screen's primary action (filled bronze); the others are outlined. */
    current: Boolean,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    /** The user started working on this card (focused one of its fields). */
    onEngage: () -> Unit,
    /** Ask under the sets how hard the last one was, while it has no answer. */
    askRir: Boolean,
    onRate: (LoggedSet, Int?) -> Unit,
    onTypingReps: (Boolean) -> Unit,
    onChooseRir: () -> Unit,
    onInputChange: (SetInput) -> Unit,
    onLog: (warmup: Boolean) -> Unit,
    onSetClick: (LoggedSet) -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val haptics = rememberHaptics()
    var extraSet by rememberSaveable { mutableStateOf(false) }
    var explained by rememberSaveable { mutableStateOf(false) }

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

    OdysseyCard(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.md, end = Space.xs, top = Space.xs, bottom = Space.xs)) {
        Column(Modifier.animateContentSize(tween(Motion.MEDIUM, easing = Motion.Settle))) {
            CardHeader(exercise, supersetLabel, unit, targets.first(), thumbnail, expanded, onExpand, onRemove, onInfo)
            if (!expanded) return@Column

            Column(Modifier.padding(end = Space.xs)) {
                SetColumns(unit, exercise.held, exercise.hasEffort())
                var number = 0
                exercise.sets.forEach { set ->
                    if (!set.warmup) number++
                    LoggedSetRow(set, number, unit, exercise.hasEffort(), record = set.id == recordSetId, onClick = { onSetClick(set) })
                }
                // Most sets are logged with the target's values, without the keyboard (and its RIR
                // row) ever opening: one tap here answers. Optional — the next set moves on.
                exercise.sets.lastOrNull()?.takeIf { askRir && !it.warmup && it.rir == null && exercise.hasEffort() }?.let { last ->
                    FieldCaption(Strings.rirQuestion, Modifier.padding(top = Space.xs))
                    RirPicker(selected = null, onSelect = { onRate(last, it) })
                }

                val planDone = !exercise.needsSets()
                if (!planDone || extraSet) {
                    NextSetRow(
                        number = number + 1,
                        target = targets.first(),
                        unit = unit,
                        held = exercise.held,
                        effort = exercise.hasEffort(),
                        input = input,
                        current = current || extraSet,
                        onEngage = onEngage,
                        onTypingReps = onTypingReps,
                        onChooseRir = onChooseRir,
                        onInputChange = onInputChange,
                        onLog = {
                            // The set is in: the keyboard would only hide the next exercise and the timer.
                            focus.clearFocus()
                            haptics.confirm()
                            onLog(input.warmup)
                            extraSet = false
                        },
                    )
                    if (!planDone) {
                        // A warm-up comes on top of the plan: the next working set still waits.
                        val now = if (input.warmup) 0 else 1
                        targets.drop(now).forEachIndexed { i, target -> UpcomingSetRow(number + 1 + now + i, target, unit, exercise.held, exercise.hasEffort()) }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    when {
                        planDone && !extraSet -> CardAction(Strings.extraSet) { extraSet = true; onEngage() }
                        // A warm-up comes before the working sets.
                        number == 0 -> CardAction(if (input.warmup) Strings.warmupOff else Strings.warmup) {
                            haptics.tick()
                            onEngage()
                            onInputChange(SetInput(warmup = !input.warmup))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (context != null) CardAction(Strings.whyTargets, expanded = explained) { explained = !explained }
                }
                if (explained && context != null) Explanation(exercise, context, topSet, trainingFor)
            }
        }
    }
}

/** A quiet text action under the sets, its words on the card's alignment lines. */
@Composable
private fun CardAction(text: String, expanded: Boolean? = null, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 0.dp),
        modifier = Modifier.heightIn(min = 48.dp).semantics {
            if (expanded != null) stateDescription = if (expanded) Strings.expandedState else Strings.collapsedState
        },
    ) { Text(text) }
}

/**
 * The picture opens the exercise's info (with the animation); the rest of the header folds and
 * unfolds the card. Folded, it says what is planned or how far it got; open, which muscles work.
 */
@Composable
private fun CardHeader(
    exercise: WorkoutExercise,
    supersetLabel: String?,
    unit: WeightUnit,
    next: SetTarget,
    thumbnail: String?,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ExerciseThumbnail(
            thumbnail,
            Modifier
                .clip(RoundedCornerShape(Radius.sm))
                .clickable(role = Role.Button, onClick = onInfo)
                .semantics { contentDescription = Strings.exerciseInfo },
            size = 48.dp,
            label = exercise.name,
        )
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(Radius.sm))
                .clickable(role = Role.Button, onClickLabel = if (expanded) Strings.hideSets else Strings.showSets) { onExpand(!expanded) }
                .padding(horizontal = Space.sm, vertical = Space.xxs),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                exercise.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val muscles = (exercise.profile.primaryMuscles + exercise.profile.secondaryMuscles).distinct().take(3)
                .map(Strings::muscle).ifEmpty { listOfNotNull(exercise.profile.muscleGroup?.let(Strings::muscleGroup)) }
            val done = exercise.workingSets()
            val line = if (expanded) muscles.joinToString(" · ") else cardSummary(exercise, next, unit)
            if (line.isNotEmpty() || supersetLabel != null) {
                Text(
                    listOfNotNull(supersetLabel, line.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                    color = if (!expanded && done > 0 && !exercise.needsSets()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(Strings.exerciseInfo) }, onClick = { menu = false; onInfo() })
                DropdownMenuItem(text = { Text(Strings.removeExercise) }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

private fun cardSummary(exercise: WorkoutExercise, next: SetTarget, unit: WeightUnit): String {
    val recommendation = TrainingGuidance.recommendation(exercise.profile)
    val min = exercise.target?.repsMin ?: recommendation?.repsMin ?: return ""
    val max = exercise.target?.targetReps ?: recommendation?.repsMax ?: return ""
    val weight = next.weightHundredths?.takeIf { it > 0 }?.let { "${formatHundredths(it)} ${unit.label}" }
    return Strings.cardSummary(exercise.workingSets(), exercise.plannedSets(), min, max, exercise.held, weight)
}

/** The five columns every set row shares; [effort] false leaves the RIR column out. */
@Composable
private fun SetRow(
    modifier: Modifier = Modifier,
    effort: Boolean,
    number: @Composable () -> Unit,
    weight: @Composable () -> Unit,
    reps: @Composable () -> Unit,
    rir: @Composable () -> Unit,
    end: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.width(DiscSize), contentAlignment = Alignment.Center) { number() }
        Box(Modifier.weight(1f)) { weight() }
        Box(Modifier.weight(1f)) { reps() }
        if (effort) Box(Modifier.width(EffortWidth), contentAlignment = Alignment.Center) { rir() }
        Box(Modifier.width(CheckWidth), contentAlignment = Alignment.Center) { end() }
    }
}

@Composable
private fun SetColumns(unit: WeightUnit, held: Boolean, effort: Boolean) = SetRow(
    Modifier.padding(top = Space.sm, bottom = Space.xxs).clearAndSetSemantics {},
    effort = effort,
    number = {},
    weight = { FieldCaption(unit.label, Modifier.padding(start = Space.xs)) },
    reps = { FieldCaption(if (held) Strings.holdRange else Strings.reps, Modifier.padding(start = Space.xs)) },
    rir = { FieldCaption(Strings.rirShort) },
    end = {},
)

/** A set's number in a disc: an ochre flame for a warm-up, filled bronze for a record. */
@Composable
private fun SetDisc(number: Int, warmup: Boolean = false, record: Boolean = false, dim: Boolean = false) {
    val (disc, ink, edge) = when {
        record -> Triple(Palette.Bronze, Palette.BronzeInk, Palette.Bronze)
        warmup -> Triple(Odyssey.warningContainer, Odyssey.warning, Odyssey.warningContainer)
        dim -> Triple(Color.Transparent, MaterialTheme.colorScheme.onSurfaceVariant, Odyssey.hairline)
        else -> Triple(Palette.Hull, MaterialTheme.colorScheme.onSurface, Palette.Stone)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(DiscSize).background(disc, CircleShape).border(BorderStroke(1.dp, edge), CircleShape),
    ) {
        if (warmup) {
            Icon(AppIcons.Flame, contentDescription = Strings.warmupSet, tint = ink, modifier = Modifier.size(16.dp))
        } else {
            Text(number.toString(), style = MaterialTheme.typography.labelMedium.merge(TabularNumbers), color = ink)
        }
    }
}

@Composable
private fun SetValue(text: String, dim: Boolean = false) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
    color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    maxLines = 1,
    // On the same line as the text inside the fields.
    modifier = Modifier.padding(start = Space.xs),
)

/** A set done; tapping it edits it. A record ends in laurel instead of the ✓. */
@Composable
private fun LoggedSetRow(set: LoggedSet, number: Int, unit: WeightUnit, effort: Boolean, record: Boolean, onClick: () -> Unit) {
    SetRow(
        Modifier.clip(RoundedCornerShape(Radius.sm)).clickable(onClickLabel = Strings.editSet, onClick = onClick).heightIn(min = 48.dp),
        effort = effort,
        number = { SetDisc(number, warmup = set.warmup, record = record) },
        weight = { SetValue(unit.format(set.weightMilli, withUnit = false)) },
        reps = { SetValue(set.reps.toString()) },
        rir = { set.rir?.let { RirBubble(it) } },
        end = {
            if (record) {
                // Kleos: the glory of a record, crowned with laurel.
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LaurelWreath(Modifier.size(width = 20.dp, height = 18.dp), color = Palette.BronzeLight, description = Strings.kleosMeaning)
                    Text(Strings.kleos.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight, maxLines = 1)
                }
            } else {
                Icon(AppIcons.Check, contentDescription = Strings.done, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        },
    )
}

/** The set to do now: two fields showing the target while empty, the effort, and ✓. */
@Composable
private fun NextSetRow(
    number: Int,
    target: SetTarget,
    unit: WeightUnit,
    held: Boolean,
    effort: Boolean,
    input: SetInput,
    current: Boolean,
    onEngage: () -> Unit,
    onTypingReps: (Boolean) -> Unit,
    onChooseRir: () -> Unit,
    onInputChange: (SetInput) -> Unit,
    onLog: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val (weight, reps) = if (input.warmup) SetPlanner.warmup(target.weightHundredths, unit) else target.weightHundredths to target.reps
    val repsName = if (held) Strings.holdRange else Strings.repsField
    Column(Modifier.padding(vertical = Space.xxs).onFocusChanged { if (it.hasFocus) onEngage() }) {
        SetRow(
            effort = effort,
            number = { SetDisc(number, warmup = input.warmup) },
            weight = {
                SetField(
                    value = input.weight,
                    target = weight?.let(::formatHundredths).orEmpty(),
                    name = Strings.weightField(unit.label),
                    error = input.error == Strings.weightInvalid,
                    onChange = { onInputChange(input.copy(weight = it.take(8))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
            },
            reps = {
                SetField(
                    value = input.reps,
                    target = if (reps > 0) reps.toString() else "",
                    name = repsName,
                    error = input.error == Strings.repsInvalid,
                    onChange = { text -> onInputChange(input.copy(reps = text.filter(Char::isDigit).take(4))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.onFocusChanged { onTypingReps(it.isFocused) },
                )
            },
            rir = { if (!input.warmup) EffortCell(input.rir, target.rir, onChooseRir) },
            end = {
                // Same size and target either way; only the card being worked on gets the filled
                // bronze, so the screen has one primary action, not one per card.
                if (current) {
                    FilledIconButton(onClick = onLog, modifier = Modifier.size(48.dp)) {
                        Icon(AppIcons.Check, contentDescription = Strings.logSet)
                    }
                } else {
                    OutlinedIconButton(
                        onClick = onLog,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(48.dp),
                    ) { Icon(AppIcons.Check, contentDescription = Strings.logSet, tint = MaterialTheme.colorScheme.primary) }
                }
            },
        )
        val below = Modifier.padding(start = DiscSize + Space.xs * 2, top = Space.xxs)
        when {
            input.error != null -> Text(input.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = below)
            input.warmup -> Text(Strings.warmupHint, color = Odyssey.warning, style = MaterialTheme.typography.bodySmall, modifier = below)
            else -> LastTimeLine(target, unit, held, below)
        }
    }
}

/** A set still to come: its target, dimmed. */
@Composable
private fun UpcomingSetRow(number: Int, target: SetTarget, unit: WeightUnit, held: Boolean, effort: Boolean) {
    val weight = target.weightHundredths?.let(::formatHundredths)
    val spoken = Strings.upcomingSet(number, weight?.let { "$it ${unit.label}" }, Strings.repsOrSeconds(target.reps, held), target.rir.takeIf { effort })
    Column(Modifier.heightIn(min = 40.dp).padding(vertical = Space.xxs).clearAndSetSemantics { contentDescription = spoken }) {
        SetRow(
            effort = effort,
            number = { SetDisc(number, dim = true) },
            weight = { SetValue(weight ?: "–", dim = true) },
            reps = { SetValue(target.reps.toString(), dim = true) },
            rir = { target.rir?.let { TargetRir(it) } },
            end = {},
        )
        LastTimeLine(target, unit, held, Modifier.padding(start = DiscSize + Space.xs * 2))
    }
}

/** The same set in the previous workout. */
@Composable
private fun LastTimeLine(target: SetTarget, unit: WeightUnit, held: Boolean, modifier: Modifier) {
    val last = target.last ?: return
    val reps = if (held) "${last.reps} s" else last.reps.toString()
    val work = when {
        last.weightMilli > 0 -> "${unit.format(last.weightMilli, withUnit = false)} × $reps"
        held -> reps
        else -> Strings.repsOrSeconds(last.reps, held = false)
    }
    val set = listOfNotNull(work, last.rir?.let { "${Strings.rirShort} ${Rir.label(it)}" })
    Text(
        Strings.lastTimeShort(set.joinToString(" · ")),
        style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** The reps in reserve aimed for: a ring in the effort's colour, not yet the filled bubble of an answer. */
@Composable
private fun TargetRir(rir: Int) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(24.dp).border(1.5.dp, rirColor(rir), CircleShape)) {
        Text(Rir.label(rir), style = MaterialTheme.typography.labelMedium.merge(TabularNumbers), color = rirColor(rir), maxLines = 1)
    }
}

/** The effort given so far (filled) or aimed for (ring); tapping opens the row of bubbles. */
@Composable
private fun EffortCell(chosen: Int?, target: Int?, onChoose: () -> Unit) {
    val spoken = when {
        chosen != null -> Strings.rirDescription(chosen)
        target != null -> Strings.rirTarget(target)
        else -> Strings.rirChoose
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = EffortWidth, height = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onChoose)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick { onChoose(); true }
            },
    ) {
        when {
            chosen != null -> RirBubble(chosen)
            target != null -> TargetRir(target)
            else -> Box(Modifier.size(24.dp).border(1.dp, Palette.Stone, CircleShape))
        }
    }
}

/** A number field narrow enough for five columns on a small phone. Empty, it shows the [target], dimmed. */
@Composable
private fun SetField(
    value: String,
    target: String,
    name: String,
    error: Boolean,
    onChange: (String) -> Unit,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.sm)
    val edge = when {
        error -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val style = MaterialTheme.typography.bodyLarge.merge(TabularNumbers)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = name
                if (value.isEmpty() && target.isNotEmpty()) stateDescription = Strings.fieldTarget(target)
            },
        decorationBox = { field ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .height(48.dp)
                    .background(Palette.Hull, shape)
                    .border(if (focused) 2.dp else 1.dp, edge, shape)
                    .padding(horizontal = Space.xs),
            ) {
                if (value.isEmpty()) {
                    Text(target, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
                }
                field()
            }
        },
    )
}

/** Why these targets, when the exercise was last done and the rest to come: for who asks. */
@Composable
private fun Explanation(exercise: WorkoutExercise, context: ExerciseContext, topSet: Boolean, focus: TrainingFocus?) {
    val lines = buildList {
        val suggestion = context.suggestion
        when {
            suggestion != null -> add(Strings.suggestionReason(suggestion, exercise.held))
            context.lastWorking.isNotEmpty() -> add(Strings.suggestionsOff)
            else -> add(Strings.firstTime)
        }
        if (topSet) add(Strings.topSetReason)
        context.last?.let { add("${Strings.lastTime}: ${it.startedAt.shortDate()}") }
        val rest = exercise.target?.restSeconds ?: TrainingGuidance.restAfter(exercise.profile, null, false, focus = focus)
        add("${Strings.restTimer}: ${if (exercise.target?.restSeconds == null) "~" else ""}${Strings.formatSeconds(rest)}")
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.xxs), modifier = Modifier.padding(bottom = Space.xs)) {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private val WarmupToggleWidth = 48.dp

/** The flame box of the edit dialog's warm-up switch (its whole row is the toggle). */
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
    held: Boolean,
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
                    FieldCaption(if (held) Strings.holdRange else Strings.repsField, Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = input.reps,
                        onValueChange = { text -> input = input.copy(reps = text.filter(Char::isDigit).take(4), error = null) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (held) Strings.holdRange else Strings.repsField },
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
                if (!input.warmup && !held) {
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
