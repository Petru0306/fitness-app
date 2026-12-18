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
import androidx.compose.material3.IconButton
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroup
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.ui.Strings

private val ThumbnailSize = 48.dp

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
 * The grey line under an exercise's name: "Personalizat" for one's own; otherwise its equipment
 * ("Bară"), or — when the list is already filtered to one equipment, which every row would repeat —
 * the muscles it works ("Biceps, Antebrațe"), falling back to its group.
 */
fun exerciseSubtitle(exercise: LibraryExercise, section: MuscleGroupSection, equipmentFiltered: Boolean): String? = when {
    exercise.custom -> Strings.custom
    equipmentFiltered -> exercise.primaryMuscles.takeIf { it.isNotEmpty() }?.joinToString(", ", transform = Strings::muscle)
        ?: Strings.muscleGroup(section.muscleGroupName)
    else -> exercise.equipment?.let(Strings::equipment)
}

/** A muscle-group chip: the section id and its (English key) name, translated when shown. */
data class MuscleGroupChip(val id: String, val name: String)

/** The groups that have exercises, in the library's order (the order of the list's headers). */
fun List<MuscleGroupSection>.muscleGroupChips(): List<MuscleGroupChip> =
    filter { it.exercises.isNotEmpty() }.map { MuscleGroupChip(it.muscleGroupId, it.muscleGroupName) }

/** Only the group [muscleGroupId]; null keeps everything. */
fun List<MuscleGroupSection>.filterByMuscleGroup(muscleGroupId: String?): List<MuscleGroupSection> =
    if (muscleGroupId == null) this else filter { it.muscleGroupId == muscleGroupId }

/**
 * The filters under the search box, on one row that starts on the screen keyline and scrolls edge
 * to edge (a soft fade at an edge says there are more chips that way):
 * - first, "Echipament ▾" — a chip that opens a menu (one choice out of ~12, rarely changed), and
 *   shows the choice when set, in its selected state;
 * - after a hairline, the muscle groups — the list is grouped by them, so they're the chips one
 *   taps: "Toate", then one per group; tapping the selected one goes back to "Toate".
 * Chips are 32dp tall but get the 48dp touch area from Material; selected ones are bronze
 * ([OdysseyFilterChip]). A selected chip that sits cut off at an edge slides fully into view.
 */
@Composable
fun LibraryFilters(
    muscleGroups: List<MuscleGroupChip>,
    selectedGroup: String?,
    onSelectGroup: (String?) -> Unit,
    equipmentKeys: List<String>,
    selectedEquipment: String?,
    onSelectEquipment: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (muscleGroups.isEmpty() && equipmentKeys.isEmpty()) return
    val state = rememberLazyListState()
    val reducedMotion = LocalReducedMotion.current
    val context = with(LocalDensity.current) { Space.xl.roundToPx() }
    // Item indexes: [equipment, divider,] "Toate", then the groups.
    val firstGroupIndex = if (equipmentKeys.isNotEmpty()) 2 else 0
    val selectedIndex = selectedGroup?.let { id -> muscleGroups.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(firstGroupIndex + 1) }
    LaunchedEffect(selectedIndex) {
        val index = selectedIndex ?: return@LaunchedEffect
        state.bringIntoView(index, context, animate = !reducedMotion)
    }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = Space.screen),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = Space.xxs)
            .edgeFade(start = state.canScrollBackward, end = state.canScrollForward),
    ) {
        if (equipmentKeys.isNotEmpty()) {
            item(key = "equipment") { EquipmentChip(equipmentKeys, selectedEquipment, onSelectEquipment) }
            item(key = "divider") {
                Box(Modifier.padding(horizontal = Space.xxs).width(1.dp).height(Space.lg).background(Odyssey.hairline))
            }
        }
        item(key = "all-groups") {
            OdysseyFilterChip(selected = selectedGroup == null, onClick = { onSelectGroup(null) }, label = Strings.allMuscleGroups)
        }
        items(muscleGroups, key = { it.id }) { group ->
            OdysseyFilterChip(
                selected = selectedGroup == group.id,
                onClick = { onSelectGroup(if (selectedGroup == group.id) null else group.id) },
                label = Strings.muscleGroup(group.name),
            )
        }
    }
}

/**
 * Scrolls a row just enough for item [index] to be whole, with [contextPx] of the next one showing
 * (so it's clear the row goes on); nothing moves when it's already fully visible.
 */
private suspend fun LazyListState.bringIntoView(index: Int, contextPx: Int, animate: Boolean) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    val viewStart = info.viewportStartOffset + info.beforeContentPadding
    val viewEnd = info.viewportEndOffset - info.afterContentPadding
    val by = when {
        item == null -> null
        item.offset < viewStart -> (item.offset - viewStart - contextPx).toFloat()
        item.offset + item.size > viewEnd -> (item.offset + item.size - viewEnd + contextPx).toFloat()
        else -> return
    }
    when {
        by == null && animate -> animateScrollToItem(index)
        by == null -> scrollToItem(index)
        animate -> animateScrollBy(by)
        else -> scrollBy(by)
    }
}

@Composable
private fun EquipmentChip(keys: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selectedName = selected?.let(Strings::equipment)
    Box {
        // The label is the choice ("Bară ▾"), so no check in front; bronze while it filters.
        OdysseyFilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = selectedName ?: Strings.equipmentFilter,
            showCheck = false,
            trailingIcon = AppIcons.ArrowDown,
            modifier = Modifier.semantics { contentDescription = Strings.equipmentFilterLabel(selectedName) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf<String?>(null) + keys).forEach { key ->
                DropdownMenuItem(
                    text = { Text(key?.let(Strings::equipment) ?: Strings.allEquipment) },
                    // A check on the current choice, so the menu reads as a single choice.
                    trailingIcon = if (key == selected) {
                        { Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onSelect(key)
                    },
                )
            }
        }
    }
}

/**
 * Under the filters while searching or filtering: how many exercises match, so a change is felt
 * before scrolling (announced politely to a screen reader), and at the end "Șterge filtrele" — the
 * quick way back to the whole library, there only while something narrows it. The text button's
 * own inset is pulled out (offset) so its word ends on the screen keyline.
 */
@Composable
fun ResultCount(sections: List<MuscleGroupSection>, onClearFilters: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = Space.screen, end = Space.screen),
    ) {
        Text(
            Strings.exerciseCount(sections.sumOf { it.exercises.size }),
            style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = onClearFilters, modifier = Modifier.offset(x = Space.sm)) { Text(Strings.clearFilters) }
    }
}

/**
 * Nothing matches. Says why in words — the search ("Nimic pentru „x””) or the filters — and offers
 * the way out: clearing the filters when there are some, otherwise creating the exercise under the
 * searched name when the screen can ([onCreate]; the Exercises tab has its own "Exercițiu nou" button
 * and only points to it, so the screen keeps a single bronze action).
 */
@Composable
fun NoExerciseResults(
    query: String,
    filtered: Boolean,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
    onCreate: ((String) -> Unit)? = null,
) {
    val searched = query.isNotBlank()
    val text = when {
        filtered -> Strings.noResultsFiltered
        searched && onCreate == null -> "${Strings.noResultsForQuery(query)} ${Strings.noResultsCreateHint}"
        searched -> Strings.noResultsForQuery(query)
        else -> Strings.noResults
    }
    val (label, action) = when {
        filtered -> Strings.clearFilters to onClearFilters
        searched && onCreate != null -> Strings.createNamed(query) to { onCreate(query.trim()) }
        else -> null to null
    }
    // Scrollable, so the keyboard never pushes the action out of reach.
    LazyColumn(modifier.fillMaxSize()) {
        item {
            EmptyState(text, title = Strings.noResultsTitle, actionLabel = label, onAction = action, art = AppIcons.Search)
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
    val focus = LocalFocusManager.current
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
        // Results update while typing; the keyboard's search key only puts the keyboard away,
        // uncovering the list.
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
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
    /** What a tap on a row does, said to a screen reader ("Alege" in the picker, "Deschide" in the tab). */
    clickLabel: String = Strings.openExerciseAction,
    /**
     * False when one muscle group is filtered: its header would only repeat the chip and the result
     * count above ("Biceps · 10" under "10 exerciții"), so the rows start right away.
     */
    showGroupHeaders: Boolean = true,
    /**
     * True when an equipment filter is on: every row would say the same equipment, so the subtitle
     * names the muscles worked instead.
     */
    equipmentFiltered: Boolean = false,
) {
    if (sections.isEmpty()) {
        EmptyState(Strings.noResults, modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
        sections.forEach { section ->
            if (showGroupHeaders) {
                stickyHeader(key = "header-${section.muscleGroupId}") {
                    // The group and how many it holds ("Piept · 42"), pinned while its rows scroll under it.
                    GroupHeader(
                        "${Strings.muscleGroup(section.muscleGroupName)} · ${section.exercises.size}",
                        sticky = true,
                        padding = PaddingValues(horizontal = Space.screen, vertical = Space.xs),
                    )
                }
            }
            items(section.exercises, key = { it.id }) { exercise ->
                // At least 64dp tall (a 48dp thumbnail + Space.xs above and below), the whole row one target;
                // in the picker the ⓘ at the end is its own 48dp target, its glyph near the keyline.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClickLabel = clickLabel) { onExerciseClick(exercise) }
                        .padding(start = Space.md, end = if (onInfoClick == null) Space.md else Space.xxs, top = Space.xs, bottom = Space.xs),
                ) {
                    ExerciseThumbnail(exercise.thumbnailUrl, size = ThumbnailSize, label = exercise.name)
                    Column(Modifier.weight(1f)) {
                        Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                        // A plain fact in grey (not the Aegean of links), see [exerciseSubtitle].
                        exerciseSubtitle(exercise, section, equipmentFiltered)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (onInfoClick != null) {
                        IconButton(onClick = { onInfoClick(exercise) }) {
                            Icon(AppIcons.Info, contentDescription = Strings.exerciseInfo, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                // Under the name, not the thumbnail: row keyline + thumbnail + its gap.
                HorizontalDivider(Modifier.padding(start = Space.md + ThumbnailSize + Space.sm), color = Odyssey.hairline)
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
            // Captions above the fields, as in the routine editor (no floating labels).
            Column {
                FieldCaption(Strings.exerciseName, Modifier.padding(bottom = Space.xxs))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = Strings.exerciseName },
                )
                Spacer(Modifier.height(Space.sm))
                FieldCaption(Strings.muscleGroup, Modifier.padding(bottom = Space.xxs))
                Box {
                    OutlinedTextField(
                        value = group?.let { Strings.muscleGroup(it.name) } ?: "",
                        onValueChange = {},
                        readOnly = true,
                        placeholder = { Text(Strings.chooseMuscleGroup) },
                        trailingIcon = { Icon(AppIcons.ArrowDown, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // A read-only field swallows taps; this layer opens the menu instead.
                    Box(
                        Modifier.matchParentSize()
                            .clickable(onClickLabel = Strings.chooseMuscleGroup) { expanded = true }
                            .semantics { contentDescription = Strings.muscleGroup },
                    )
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
