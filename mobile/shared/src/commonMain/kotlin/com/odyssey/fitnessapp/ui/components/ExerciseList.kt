package com.odyssey.fitnessapp.ui.components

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

/** Sections filtered by a case- and diacritics-insensitive search on the exercise name. */
fun List<MuscleGroupSection>.filterByName(query: String): List<MuscleGroupSection> {
    val q = query.trim().normalizeForSearch()
    if (q.isEmpty()) return this
    return mapNotNull { section ->
        section.exercises.filter { q in it.name.normalizeForSearch() }
            .takeIf { it.isNotEmpty() }
            ?.let { section.copy(exercises = it) }
    }
}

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

/** One chip per equipment; tapping the selected one clears the filter. */
@Composable
fun EquipmentFilter(keys: List<String>, selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    if (keys.isEmpty()) return
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier.fillMaxWidth().padding(bottom = 4.dp),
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

private fun String.normalizeForSearch(): String = lowercase()
    .replace('ă', 'a').replace('â', 'a').replace('î', 'i').replace('ș', 's').replace('ş', 's')
    .replace('ț', 't').replace('ţ', 't')

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(Strings.search) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExerciseList(
    sections: List<MuscleGroupSection>,
    onExerciseClick: (LibraryExercise) -> Unit,
    modifier: Modifier = Modifier,
    /** When set (e.g. in the picker, where a tap selects), each row gets an info button. */
    onInfoClick: ((LibraryExercise) -> Unit)? = null,
) {
    if (sections.isEmpty()) {
        EmptyState(Strings.noResults, modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        sections.forEach { section ->
            stickyHeader(key = "header-${section.muscleGroupId}") {
                Text(
                    Strings.muscleGroup(section.muscleGroupName),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(section.exercises, key = { it.id }) { exercise ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { onExerciseClick(exercise) }
                        .padding(start = 16.dp, end = if (onInfoClick == null) 16.dp else 4.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    ExerciseThumbnail(exercise.thumbnailUrl)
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
                Spacer(Modifier.height(12.dp))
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
