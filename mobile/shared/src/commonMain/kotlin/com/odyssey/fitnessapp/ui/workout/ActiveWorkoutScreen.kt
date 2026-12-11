package com.odyssey.fitnessapp.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.PrefetchImages
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.clock
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.platform.RequestNotificationPermission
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
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val contexts by viewModel.contexts.collectAsStateWithLifecycle()
    val inputs by viewModel.inputs.collectAsStateWithLifecycle()

    RequestNotificationPermission()

    val workout = when (val s = state) {
        ActiveWorkoutState.Loading -> {
            Loading()
            return
        }
        ActiveWorkoutState.None -> {
            LaunchedEffect(Unit) { onClose() }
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
                        Text(workout.routineName ?: Strings.freeWorkout)
                        ElapsedTime(workout)
                    }
                },
                actions = {
                    Button(onClick = {
                        if (workout.exercises.all { it.sets.isEmpty() }) confirmEmptyFinish = true
                        else viewModel.finish(workout.id)
                    }) { Text(Strings.finish) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = null) }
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
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            if (workout.exercises.isEmpty()) item { EmptyState(Strings.emptyWorkout) }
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
                )
            }
            item {
                OutlinedButton(onClick = onPickExercise, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Add, contentDescription = null)
                    Text(Strings.addExercise, Modifier.padding(start = 4.dp))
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
    Text(elapsed.clock(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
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
) {
    var menu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 12.dp)) {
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
                    IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = null) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(Strings.removeExercise) }, onClick = { menu = false; onRemove() })
                    }
                }
            }

            PreviousPerformance(context, unit)
            SetsAgainstRecommendation(exercise)

            if (exercise.sets.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                exercise.sets.forEach { set -> SetRow(set, unit, onClick = { onSetClick(set) }) }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                OutlinedTextField(
                    value = input.weight,
                    onValueChange = { onInputChange(input.copy(weight = it.take(8))) },
                    label = { Text(unit.label) },
                    singleLine = true,
                    isError = input.error == Strings.weightInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = input.reps,
                    onValueChange = { text -> onInputChange(input.copy(reps = text.filter(Char::isDigit).take(4))) },
                    label = { Text(Strings.reps) },
                    singleLine = true,
                    isError = input.error == Strings.repsInvalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = input.warmup,
                    onClick = { onInputChange(input.copy(warmup = !input.warmup)) },
                    label = { Text(Strings.warmupShort) },
                )
                FilledIconButton(onClick = {
                    // The set is in: the keyboard would only hide the next exercise and the timer.
                    focus.clearFocus()
                    onLog()
                }) { Icon(AppIcons.Check, contentDescription = Strings.logSet) }
            }
            input.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
        modifier = Modifier.padding(top = 4.dp),
    )
    val suggestion = context.suggestion ?: return
    if (suggestion.type == SuggestionType.NO_HISTORY) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.padding(top = 6.dp),
    ) {
        Text(
            "${Strings.suggestion(suggestion)}: " +
                "${suggestion.weightHundredths?.let { formatHundredths(it) + " " + unit.label } ?: ""} × ${suggestion.reps}",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Working sets done against the recommended range for this kind of exercise: neutral until the
 * range is reached, then in the primary colour; a gentle warning past its top.
 */
@Composable
private fun SetsAgainstRecommendation(exercise: WorkoutExercise) {
    val recommendation = TrainingGuidance.recommendation(exercise.profile) ?: return
    val done = exercise.sets.count { !it.warmup }
    val color = when {
        done > recommendation.setsMax -> MaterialTheme.colorScheme.tertiary
        recommendation.setsInRange(done) -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        "${Strings.setsProgress(done, recommendation)} · ${Strings.range(recommendation.repsMin, recommendation.repsMax)}" +
            if (recommendation.holdSeconds) " s" else " rep.",
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun SetRow(set: LoggedSet, unit: WeightUnit, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
    ) {
        Text(
            if (set.warmup) Strings.warmupShort else set.setNumber.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = if (set.warmup) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(32.dp),
        )
        Text(
            "${unit.format(set.weightMilli)} × ${set.reps}",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (!set.warmup && set.weightMilli > 0) {
            // Provisional, computed here; the synced personal records are the server's numbers.
            Text(
                "1RM ≈ ${unit.format(Progression.epleyMilli(set.weightMilli, set.reps), withUnit = false)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RestTimerBar(
    state: RestTimerState,
    showPermissionHint: Boolean,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    onAllow: () -> Unit,
) {
    val remaining by produceState(state.endsAt - Clock.System.now(), state) {
        while (true) {
            value = state.endsAt - Clock.System.now()
            delay(200.milliseconds)
        }
    }
    val remainingSeconds = remaining.inWholeMilliseconds.coerceAtLeast(0).let { (it + 999) / 1000 }.toInt()
    Surface(tonalElevation = 6.dp, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
            LinearProgressIndicator(
                progress = { (remainingSeconds.toFloat() / state.totalSeconds).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(Strings.restTimer, style = MaterialTheme.typography.labelMedium)
                    Text(Strings.formatSeconds(remainingSeconds), style = MaterialTheme.typography.headlineSmall)
                }
                TextButton(onClick = { onAdjust(-15) }) { Text("−15") }
                TextButton(onClick = { onAdjust(15) }) { Text("+15") }
                TextButton(onClick = onSkip) { Text(Strings.skip) }
            }
            if (showPermissionHint) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Strings.alarmPermissionHint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
