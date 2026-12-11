package com.odyssey.fitnessapp.ui.routine

import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.theme.Palette
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.RoutineProblem
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.Loading

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    viewModel: RoutineEditorViewModel,
    onPickExercise: () -> Unit,
    onExerciseInfo: (exerciseId: String) -> Unit,
    onDone: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) Strings.newRoutine else Strings.editRoutine) },
                navigationIcon = { BackButton(onDone) },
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = { Text(Strings.routineName) },
                    singleLine = true,
                    isError = problem == RoutineProblem.NameMissing || problem == RoutineProblem.NameTooLong,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            problem?.let {
                item {
                    Text(
                        when (it) {
                            RoutineProblem.NameMissing -> Strings.errorRoutineName
                            RoutineProblem.NameTooLong -> Strings.errorRoutineNameLong
                            RoutineProblem.NoExercises -> Strings.errorRoutineEmpty
                            RoutineProblem.TooManyExercises -> Strings.errorRoutineTooMany
                            is RoutineProblem.InvalidTarget -> Strings.errorRoutineTarget
                        },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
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
            item {
                OutlinedButton(onClick = onPickExercise, modifier = Modifier.fillMaxWidth()) {
                    Icon(AppIcons.Add, contentDescription = null)
                    Text(Strings.addExercise, Modifier.padding(start = 4.dp))
                }
            }
        }
    }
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
    OdysseyCard(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(),
        // Superset members in Aegean: the group reads as one block.
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Palette.Plank,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExerciseTitle(exercise.name, onInfo, Modifier.weight(1f))
                IconButton(onClick = onMoveUp, enabled = !isFirst) { Icon(AppIcons.ArrowUp, Strings.moveUp) }
                IconButton(onClick = onMoveDown, enabled = !isLast) { Icon(AppIcons.ArrowDown, Strings.moveDown) }
                IconButton(onClick = onRemove) { Icon(AppIcons.Delete, Strings.delete) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 12.dp)) {
                NumberField(Strings.sets, exercise.sets, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(sets = v) } }
                NumberField(Strings.repsMin, exercise.repsMin, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(repsMin = v) } }
                NumberField(Strings.repsMax, exercise.reps, invalid, Modifier.weight(1f)) { v -> onChange { it.copy(reps = v) } }
                NumberField(Strings.rest, exercise.rest, invalid, Modifier.weight(1.2f), placeholder = Strings.auto) { v ->
                    onChange { it.copy(rest = v) }
                }
            }
            exercise.recommendation?.let { r ->
                Text(
                    Strings.recommendedShort(r),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 4.dp, end = 12.dp),
                )
            }
            if (!isLast) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = exercise.linkedToNext,
                        onCheckedChange = { checked -> onChange { it.copy(linkedToNext = checked) } },
                    )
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
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter(Char::isDigit).take(4)) },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}
