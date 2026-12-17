package com.odyssey.fitnessapp.ui.components

import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.ui.Strings

/** Only exercises done with [equipment] (a library key); null keeps everything. */
fun List<MuscleGroupSection>.filterByEquipment(equipment: String?): List<MuscleGroupSection> {
    if (equipment == null) return this
    return mapNotNull { section ->
        section.exercises.filter { it.equipment == equipment }
            .takeIf { it.isNotEmpty() }
            ?.let { section.copy(exercises = it) }
    }
}

/** The equipment keys present in the library, in [Strings.equipmentOrder] (unknown keys last). */
fun List<MuscleGroupSection>.equipmentKeys(): List<String> {
    val present = flatMap { s -> s.exercises.mapNotNull { it.equipment } }.toSet()
    return present.sortedWith(compareBy({ Strings.equipmentOrder.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it }))
}

/**
 * One chip per equipment; tapping the selected one clears the filter. The row starts on the screen
 * keyline and scrolls edge to edge; a soft fade at an edge says there are more chips that way.
 */
@Composable
fun EquipmentFilter(keys: List<String>, selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    if (keys.isEmpty()) return
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        contentPadding = PaddingValues(horizontal = Space.screen),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = Space.xxs)
            .edgeFade(start = state.canScrollBackward, end = state.canScrollForward),
    ) {
        item(key = "all") {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(Strings.allEquipment) })
        }
        items(keys, key = { it }) { key ->
            FilterChip(
                selected = selected == key,
                onClick = { onSelect(if (selected == key) null else key) },
                label = { Text(Strings.equipment(key)) },
            )
        }
    }
}

/** Fades the content out over [Space.xl] at the edges that have more to scroll to. */
private fun Modifier.edgeFade(start: Boolean, end: Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = Space.xl.toPx()
            if (end) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = size.width - fade, endX = size.width),
                    blendMode = BlendMode.DstOut,
                )
            }
            if (start) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = 0f, endX = fade),
                    blendMode = BlendMode.DstOut,
                )
            }
        }

/**
 * The search box: a filled field on the Hull surface with a search glyph in front and, once there
 * is text, a clear button at the end; the edge turns bronze while typing.
 */
@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(Strings.search) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(AppIcons.Close, contentDescription = Strings.clearSearch)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(Radius.md),
        colors = searchFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.xs),
    )
}

/** Colours of every search box (exercises, foods): Hull fill, hairline edge, bronze while focused. */
@Composable
fun searchFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Palette.Hull,
    unfocusedContainerColor = Palette.Hull,
    focusedBorderColor = Palette.Bronze,
    unfocusedBorderColor = Odyssey.hairline,
    focusedLeadingIconColor = Palette.Bronze,
    unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExerciseList(
    sections: List<MuscleGroupSection>,
    onExerciseClick: (LibraryExercise) -> Unit,
    modifier: Modifier = Modifier,
    /** When set (e.g. in the picker, where a tap selects), each row gets an info button. */
    onInfoClick: ((LibraryExercise) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(),
    /** Hoisted so a screen can react to scrolling (e.g. shrink its floating button). */
    state: LazyListState = rememberLazyListState(),
) {
    if (sections.isEmpty()) {
        EmptyState(Strings.noResults, modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
        sections.forEach { section ->
            stickyHeader(key = "header-${section.muscleGroupId}") {
                GroupHeader(
                    Strings.muscleGroup(section.muscleGroupName),
                    sticky = true,
                    padding = PaddingValues(horizontal = Space.screen, vertical = Space.xs),
                )
            }
            items(section.exercises, key = { it.id }) { exercise ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { onExerciseClick(exercise) }
                        .padding(start = Space.md, end = if (onInfoClick == null) Space.md else Space.xxs, top = Space.xs, bottom = Space.xs),
                ) {
                    ExerciseThumbnail(exercise.thumbnailUrl, label = exercise.name)
                    Column(Modifier.weight(1f)) {
                        Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                        val subtitle = if (exercise.custom) Strings.custom else exercise.equipment?.let(Strings::equipment)
                        subtitle?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    if (onInfoClick != null) {
                        IconButton(onClick = { onInfoClick(exercise) }) {
                            Icon(AppIcons.Info, contentDescription = Strings.exerciseInfo, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(start = 76.dp))
            }
        }
    }
}

/** Name + muscle group; works offline (the exercise syncs later). */
@Composable
fun NewExerciseDialog(
    muscleGroups: List<MuscleGroup>,
    initialName: String,
    onCreate: (name: String, muscleGroupId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName.trim()) }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val valid = name.isNotBlank() && name.trim().length <= 255 && group != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.newExercise) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(Strings.exerciseName) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Space.sm))
                Box {
                    OutlinedTextField(
                        value = group?.let { Strings.muscleGroup(it.name) } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(Strings.muscleGroup) },
                        trailingIcon = { Icon(AppIcons.ArrowDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // A read-only field swallows taps; this layer opens the menu instead.
                    Box(Modifier.matchParentSize().clickable { expanded = true })
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        muscleGroups.sortedBy { Strings.muscleGroup(it.name) }.forEach { mg ->
                            DropdownMenuItem(
                                text = { Text(Strings.muscleGroup(mg.name)) },
                                onClick = {
                                    group = mg
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { group?.let { onCreate(name.trim(), it.id) } }, enabled = valid) { Text(Strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.cancel) } },
    )
}
