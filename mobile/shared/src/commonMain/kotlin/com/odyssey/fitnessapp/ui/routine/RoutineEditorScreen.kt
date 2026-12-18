package com.odyssey.fitnessapp.ui.routine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.odyssey.fitnessapp.data.repository.RoutineProblem
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseTitle
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.UndoSnackbar
import com.odyssey.fitnessapp.ui.components.exerciseTitleFirstLineOffset
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers

/**
 * Creating or editing a routine. One line of reading: the name, then EXERCIȚII with the cards in
 * order, then "add". Each message sits by what it's about (the name's under the name, a bad target
 * in its card, "add at least one" by the add button). Reordering stays one tap away on the arrows;
 * the superset link and removing an exercise are in the card's menu. Leaving with unsaved edits
 * asks first (back arrow and system back alike).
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
        snackbarHost = { UndoSnackbar(viewModel.undo) },
    ) { padding ->
        if (state.loading) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        val problem = state.problem
        // No spacedBy: a superset's cards are joined by a link instead of the usual gap, so each
        // item carries its own space below (Space.sm between cards, as everywhere).
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.lg),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            item(key = "name") {
                val nameProblem = when (problem) {
                    RoutineProblem.NameMissing -> Strings.errorRoutineName
                    RoutineProblem.NameTooLong -> Strings.errorRoutineNameLong
                    else -> null
                }
                // Caption above, as for every field of the editor (no floating label).
                Column {
                    FieldCaption(Strings.routineName, Modifier.padding(bottom = Space.xxs))
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::onNameChange,
                        placeholder = { Text(Strings.routineNamePlaceholder) },
                        singleLine = true,
                        isError = nameProblem != null,
                        supportingText = nameProblem?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.routineName },
                    )
                }
            }
            item(key = "exercises-header") {
                SectionHeader(
                    if (state.exercises.isEmpty()) Strings.routineExercises
                    else "${Strings.routineExercises} · ${state.exercises.size}",
                    Modifier.padding(top = Space.section, bottom = Space.sm),
                )
            }
            if (state.exercises.isEmpty()) {
                item(key = "empty") {
                    OdysseyCard(Modifier.fillMaxWidth()) {
                        EmptyState(
                            Strings.routineEmptyText,
                            title = Strings.routineEmptyTitle,
                            actionLabel = Strings.addExercise,
                            onAction = onPickExercise,
                        )
                        if (problem == RoutineProblem.NoExercises) ProblemText(Strings.errorRoutineEmpty, Modifier.fillMaxWidth())
                    }
                }
            } else {
                itemsIndexed(state.exercises, key = { _, e -> e.id }) { index, exercise ->
                    val isLast = index == state.exercises.lastIndex
                    val linkedToPrevious = index > 0 && state.exercises[index - 1].linkedToNext
                    val linkedToNext = exercise.linkedToNext && !isLast
                    Column(Modifier.padding(bottom = if (linkedToNext) 0.dp else Space.sm)) {
                        EditorExerciseCard(
                            exercise = exercise,
                            position = index + 1,
                            inSuperset = linkedToNext || linkedToPrevious,
                            invalid = (problem as? RoutineProblem.InvalidTarget)?.index == index,
                            isFirst = index == 0,
                            isLast = isLast,
                            onChange = { change -> viewModel.update(index, change) },
                            onApplyRecommendation = { viewModel.applyRecommendation(index) },
                            onToggleSuperset = { viewModel.toggleSuperset(index) },
                            onMoveUp = { viewModel.move(index, -1) },
                            onMoveDown = { viewModel.move(index, 1) },
                            onRemove = { viewModel.remove(index) },
                            onInfo = { onExerciseInfo(exercise.exerciseId) },
                        )
                        if (linkedToNext) SupersetLink()
                    }
                }
                item(key = "add") {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.padding(top = Space.xs)) {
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

private val DiscSize = 28.dp
private val LinkWidth = 2.dp

/**
 * Between two cards of a superset, in place of the gap: a bronze link down from the position disc
 * of the first card to the second's, with the word beside it — the pair reads as one block.
 */
@Composable
private fun SupersetLink() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // The link sits under the discs' centre: card keyline + half a disc − half the link.
        modifier = Modifier.padding(start = Space.md + DiscSize / 2 - LinkWidth / 2),
    ) {
        Box(Modifier.width(LinkWidth).height(Space.lg).background(Palette.Bronze))
        Spacer(Modifier.width(Space.sm))
        Text(Strings.supersetTag.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun EditorExerciseCard(
    exercise: EditorExercise,
    position: Int,
    inSuperset: Boolean,
    invalid: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onChange: ((EditorExercise) -> EditorExercise) -> Unit,
    onApplyRecommendation: () -> Unit,
    onToggleSuperset: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onInfo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
        // The card's right edge is Space.xxs for the header, whose 48dp icon buttons bring their own
        // inset (their glyphs end near the keyline); everything under it adds Space.sm to reach Space.md.
        Column(Modifier.padding(start = Space.md, end = Space.xxs, top = Space.xxs, bottom = Space.md)) {
            // Header: position, name (with ⓘ), then the order arrows and the menu — each 48dp.
            // Top-aligned: a long name wraps under itself, while the disc, ⓘ and the buttons stay
            // centred on its first line (the disc by half the difference to a 48dp control).
            Row(verticalAlignment = Alignment.Top) {
                PositionDisc(position, inSuperset, Modifier.padding(top = (48.dp - DiscSize) / 2))
                Spacer(Modifier.width(Space.sm))
                ExerciseTitle(exercise.name, onInfo, Modifier.weight(1f).padding(top = exerciseTitleFirstLineOffset()))
                IconButton(onClick = onMoveUp, enabled = !isFirst) { Icon(AppIcons.ArrowUp, Strings.moveUp) }
                IconButton(onClick = onMoveDown, enabled = !isLast) { Icon(AppIcons.ArrowDown, Strings.moveDown) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (!isLast) {
                            DropdownMenuItem(
                                text = { Text(Strings.supersetWithNext) },
                                // A check when on, so the item reads as a switch.
                                trailingIcon = if (exercise.linkedToNext) {
                                    { Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else {
                                    null
                                },
                                onClick = { menu = false; onToggleSuperset() },
                            )
                            HorizontalDivider(color = Odyssey.hairline)
                        }
                        DropdownMenuItem(
                            text = { Text(Strings.removeExercise, color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
            TargetFields(exercise, invalid, onChange, Modifier.padding(top = Space.xs, end = Space.sm))
            if (invalid) ProblemText(Strings.errorRoutineTarget, Modifier.padding(top = Space.xs, end = Space.sm))
            exercise.recommendation?.let { r ->
                // A quiet fact on two set lines — the caption, then the values (sized to fit one line
                // beside the chip) — and the one action, apply it, only when a value is outside it.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = Space.sm, end = Space.sm)) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        FieldCaption(Strings.recommendedCaption)
                        Text(
                            Strings.recommendedCompact(r),
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (exercise.departsFromRecommendation) {
                        Spacer(Modifier.width(Space.xs))
                        AssistChip(
                            onClick = onApplyRecommendation,
                            label = { Text(Strings.applyRecommendation) },
                            border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Palette.Stone),
                            colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.semantics { contentDescription = Strings.applyRecommendationLabel },
                        )
                    }
                }
            }
        }
    }
}

/** The exercise's place in the routine, as in the session's table; bronze-edged inside a superset. */
@Composable
private fun PositionDisc(position: Int, inSuperset: Boolean, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(DiscSize)
            .background(Palette.Hull, CircleShape)
            .border(BorderStroke(1.dp, if (inSuperset) Palette.Bronze else Palette.Stone), CircleShape)
            .clearAndSetSemantics {},
    ) {
        Text(
            position.toString(),
            style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
            color = if (inSuperset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Serii | Repetări (min – max) | Pauză, captions above as in the workout. An empty rest shows
 * "Auto": the rest is then sized after each set (the recommendation under it says how long).
 */
@Composable
private fun TargetFields(
    exercise: EditorExercise,
    invalid: Boolean,
    onChange: ((EditorExercise) -> EditorExercise) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            FieldCaption(Strings.sets, Modifier.padding(bottom = Space.xxs))
            NumberField(exercise.sets, invalid, Strings.setsField, Modifier.fillMaxWidth()) { v -> onChange { it.copy(sets = v) } }
        }
        Column(Modifier.weight(2.2f)) {
            val held = exercise.recommendation?.holdSeconds == true
            FieldCaption(if (held) Strings.holdRange else Strings.repsRange, Modifier.padding(bottom = Space.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberField(exercise.repsMin, invalid, Strings.repsMinField, Modifier.weight(1f)) { v -> onChange { it.copy(repsMin = v) } }
                Text(
                    "–",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.xs).clearAndSetSemantics {},
                )
                NumberField(exercise.reps, invalid, Strings.repsMaxField, Modifier.weight(1f)) { v -> onChange { it.copy(reps = v) } }
            }
        }
        Column(Modifier.weight(1.3f)) {
            FieldCaption(Strings.rest, Modifier.padding(bottom = Space.xxs))
            NumberField(
                exercise.rest, invalid, Strings.restField, Modifier.fillMaxWidth(),
                placeholder = Strings.auto, suffix = Strings.restSuffix, last = true,
            ) { v -> onChange { it.copy(rest = v) } }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    isError: Boolean,
    spokenName: String,
    modifier: Modifier,
    placeholder: String? = null,
    suffix: String? = null,
    last: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter(Char::isDigit).take(4)) },
        placeholder = placeholder?.let {
            { Text(it, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        },
        // The unit only beside a number: an empty field shows just its placeholder ("Auto", not "Auto  s").
        suffix = suffix?.takeIf { value.isNotEmpty() }?.let { { Text(it) } },
        singleLine = true,
        isError = isError,
        textStyle = MaterialTheme.typography.bodyLarge.merge(TabularNumbers).copy(textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        modifier = modifier.semantics { contentDescription = spokenName },
    )
}
