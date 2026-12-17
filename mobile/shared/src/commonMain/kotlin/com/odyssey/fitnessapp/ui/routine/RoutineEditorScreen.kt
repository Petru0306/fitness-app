package com.odyssey.fitnessapp.ui.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.RoutineProblem
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space

/**
 * Creating or editing a routine. One line of reading: the name, then EXERCIȚII with the cards in
 * order, then "add". Each message sits by what it's about (the name's under the name, a bad target
 * in its card, "add at least one" by the add button). Reordering stays one tap away on the arrows;
 * removing an exercise is in the card's menu, so it can't be hit on the way to an arrow. Leaving
 * with unsaved edits asks first (back arrow and system back alike).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun RoutineEditorScreen(
    viewModel: RoutineEditorViewModel,
    onPickExercise: () -> Unit,
    onExerciseInfo: (exerciseId: String) -> Unit,
    onDone: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmLeave = true
        } else {
            onDone()
        }
    }
    BackHandler(enabled = !state.loading) { leave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) Strings.newRoutine else Strings.editRoutine) },
                navigationIcon = { BackButton(leave) },
                actions = {
                    TextButton(onClick = { viewModel.save(onDone) }, enabled = !state.loading && !state.saving) {
                        Text(Strings.save)
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        val problem = state.problem
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            item(key = "name") {
                val nameProblem = when (problem) {
                    RoutineProblem.NameMissing -> Strings.errorRoutineName
                    RoutineProblem.NameTooLong -> Strings.errorRoutineNameLong
                    else -> null
                }
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = { Text(Strings.routineName) },
                    singleLine = true,
                    isError = nameProblem != null,
                    supportingText = nameProblem?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "exercises-header") {
                SectionHeader(
                    if (state.exercises.isEmpty()) Strings.routineExercises
                    else "${Strings.routineExercises} · ${state.exercises.size}",
                    Modifier.padding(top = Space.sm),
                )
            }
            if (state.exercises.isEmpty()) {
                item(key = "empty") {
                    OdysseyCard(Modifier.fillMaxWidth()) {
                        EmptyState(
                            Strings.routineEmptyText,
                            title = Strings.routineEmptyTitle,
                            art = AppIcons.Add,
                            actionLabel = Strings.addExercise,
                            onAction = onPickExercise,
                        )
                        if (problem == RoutineProblem.NoExercises) ProblemText(Strings.errorRoutineEmpty, Modifier.fillMaxWidth())
                    }
                }
            } else {
                itemsIndexed(state.exercises, key = { _, e -> e.id }) { index, exercise ->
                    val inSupersetWithPrevious = index > 0 && state.exercises[index - 1].linkedToNext
                    EditorExerciseCard(
                        exercise = exercise,
                        highlighted = exercise.linkedToNext || inSupersetWithPrevious,
                        invalid = (problem as? RoutineProblem.InvalidTarget)?.index == index,
                        isFirst = index == 0,
                        isLast = index == state.exercises.lastIndex,
                        onChange = { change -> viewModel.update(index, change) },
                        onMoveUp = { viewModel.move(index, -1) },
                        onMoveDown = { viewModel.move(index, 1) },
                        onRemove = { viewModel.remove(index) },
                        onInfo = { onExerciseInfo(exercise.exerciseId) },
                    )
                }
                item(key = "add") {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        if (problem == RoutineProblem.TooManyExercises) ProblemText(Strings.errorRoutineTooMany)
                        SecondaryButton(Strings.addExercise, onPickExercise, Modifier.fillMaxWidth(), icon = AppIcons.Add)
                    }
                }
            }
        }
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = Strings.discardRoutineTitle,
            text = Strings.discardRoutineText,
            confirmLabel = Strings.discardRoutineConfirm,
            dismissLabel = Strings.discardRoutineDismiss,
            onConfirm = {
                confirmLeave = false
                onDone()
            },
            onDismiss = { confirmLeave = false },
        )
    }
}

@Composable
private fun ProblemText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = modifier)
}

@Composable
private fun EditorExerciseCard(
    exercise: EditorExercise,
    highlighted: Boolean,
    invalid: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onChange: ((EditorExercise) -> EditorExercise) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    OdysseyCard(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(),
        // Superset members in Aegean: the group reads as one block.
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Palette.Plank,
    ) {
        // The checkbox row is 48dp tall with the box centred, so it brings its own space below;
        // the last exercise ends on the recommendation text and needs the full Space.md.
        Column(Modifier.padding(start = Space.md, end = Space.xxs, top = Space.xxs, bottom = if (isLast) Space.md else Space.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExerciseTitle(exercise.name, onInfo, Modifier.weight(1f))
                // Order first (the frequent, harmless taps), then the menu with the one that removes.
                IconButton(onClick = onMoveUp, enabled = !isFirst) { Icon(AppIcons.ArrowUp, Strings.moveUp) }
                IconButton(onClick = onMoveDown, enabled = !isLast) { Icon(AppIcons.ArrowDown, Strings.moveDown) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(Strings.removeExercise, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.padding(end = Space.sm)) {
                NumberField(Strings.sets, exercise.sets, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(sets = v) } }
                NumberField(Strings.repsMin, exercise.repsMin, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(repsMin = v) } }
                NumberField(Strings.repsMax, exercise.reps, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(reps = v) } }
                NumberField(Strings.rest, exercise.rest, invalid, Modifier.weight(1.2f), placeholder = Strings.auto, suffix = "s") { v ->
                    onChange { it.copy(rest = v) }
                }
            }
            if (invalid) ProblemText(Strings.errorRoutineTarget, Modifier.padding(top = Space.xxs, end = Space.sm))
            exercise.recommendation?.let { r ->
                Text(
                    Strings.recommendedShort(r),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = Space.xxs, end = Space.sm),
                )
            }
            if (!isLast) {
                // The whole row toggles (48dp tall), so the box itself carries no touch padding and
                // sits on the card's keyline, under the fields, instead of 15dp further in.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier.padding(top = Space.xxs, end = Space.sm).heightIn(min = 48.dp).toggleable(
                        value = exercise.linkedToNext,
                        role = Role.Checkbox,
                        onValueChange = { checked -> onChange { it.copy(linkedToNext = checked) } },
                    ),
                ) {
                    Checkbox(checked = exercise.linkedToNext, onCheckedChange = null)
                    Text(Strings.supersetWithNext, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    isError: Boolean,
    modifier: Modifier,
    placeholder: String? = null,
    suffix: String? = null,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter(Char::isDigit).take(4)) },
        label = { Text(label, maxLines = 1) },
        placeholder = placeholder?.let { { Text(it, maxLines = 1) } },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}
