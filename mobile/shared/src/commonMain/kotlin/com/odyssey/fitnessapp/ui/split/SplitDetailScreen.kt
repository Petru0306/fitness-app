package com.odyssey.fitnessapp.ui.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.RoutineSummary
import com.odyssey.fitnessapp.data.repository.Split
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EditDialogButtons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SecondaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SplitDetailState {
    data object Loading : SplitDetailState

    /** Deleted, here or on another phone: the screen closes. */
    data object Gone : SplitDetailState

    /** [available]: routines that could still be added as days. */
    data class Ready(val split: Split, val available: List<RoutineSummary>) : SplitDetailState
}

class SplitDetailViewModel(
    private val id: String,
    private val splits: SplitRepository,
    routines: RoutineRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val state: StateFlow<SplitDetailState> = combine(splits.observeSplits(), routines.observeRoutines()) { all, every ->
        val split = all.firstOrNull { it.id == id } ?: return@combine SplitDetailState.Gone
        val days = split.days.mapTo(mutableSetOf()) { it.id }
        SplitDetailState.Ready(split, every.filter { it.id !in days })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SplitDetailState.Loading)

    fun activate() = change { splits.activate(id) }
    fun deactivate() = change { splits.deactivate() }
    fun rename(name: String) = change { splits.rename(id, name) }
    fun addDays(routineIds: List<String>) = change { splits.addDays(id, routineIds) }
    fun removeDay(routineId: String) = change { splits.removeDay(id, routineId) }
    fun moveDay(routineId: String, by: Int) = change { splits.moveDay(id, routineId, by) }
    fun delete(withRoutines: Boolean) = change { splits.delete(id, withRoutines) }

    private fun change(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            sync.requestSync()
        }
    }
}

/** One of the user's splits: its days in order, what each opens, and the few things to do with the whole. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitDetailScreen(
    viewModel: SplitDetailViewModel,
    onEditRoutine: (String) -> Unit,
    onNewRoutine: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if (state is SplitDetailState.Gone) LaunchedEffect(Unit) { onBack() }
    val ready = state as? SplitDetailState.Ready

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ready?.split?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (ready != null) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = Strings.moreOptions) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(Strings.renameSplit) }, onClick = { menu = false; renaming = true })
                                if (ready.split.active) {
                                    DropdownMenuItem(text = { Text(Strings.stopSplit) }, onClick = { menu = false; viewModel.deactivate() })
                                }
                                DropdownMenuItem(
                                    text = { Text(Strings.delete, color = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; deleting = true },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (ready == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        val split = ready.split
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.section),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "status") {
                if (split.active) {
                    Note(Strings.activeSplitNote)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Note(if (split.days.isEmpty()) Strings.emptySplitNote else Strings.inactiveSplitNote)
                        if (split.days.isNotEmpty()) PrimaryButton(Strings.activateSplit, viewModel::activate)
                    }
                }
            }
            item(key = "days-header") { SectionHeader(Strings.splitDaysTitle, Modifier.padding(top = Space.sm)) }
            itemsIndexed(split.days, key = { _, day -> day.id }) { index, day ->
                DayRow(
                    number = index + 1,
                    day = day,
                    isFirst = index == 0,
                    isLast = index == split.days.lastIndex,
                    onOpen = { onEditRoutine(day.id) },
                    onMove = { by -> viewModel.moveDay(day.id, by) },
                    onRemove = { viewModel.removeDay(day.id) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (split.days.size < SplitRepository.MAX_DAYS) {
                item(key = "add") {
                    SecondaryButton(Strings.addDay, { if (ready.available.isEmpty()) onNewRoutine() else adding = true },
                        Modifier.fillMaxWidth(), icon = AppIcons.Add)
                }
            }
        }
    }

    if (ready == null) return
    if (renaming) {
        SplitNameDialog(Strings.renameSplit, ready.split.name, onDismiss = { renaming = false }) { renaming = false; viewModel.rename(it) }
    }
    if (adding) {
        AddDaysDialog(
            ready.available,
            onNewRoutine = { adding = false; onNewRoutine() },
            onAdd = { adding = false; viewModel.addDays(it) },
            onDismiss = { adding = false },
        )
    }
    if (deleting) {
        DeleteSplitDialog(ready.split, onDelete = { deleting = false; viewModel.delete(it) }, onDismiss = { deleting = false })
    }
}

@Composable
private fun DayRow(
    number: Int,
    day: RoutineSummary,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    OdysseyCard(
        modifier.fillMaxWidth(),
        onClick = onOpen,
        contentPadding = PaddingValues(start = Space.md, top = Space.sm, bottom = Space.sm, end = Space.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Strings.splitDay(number), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(day.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Note(Strings.routineShape(day.exerciseNames.size, day.totalSets))
            }
            IconButton(onClick = { onMove(-1) }, enabled = !isFirst) {
                Icon(AppIcons.ArrowUp, contentDescription = "${Strings.moveUp}: ${day.name}", tint = if (isFirst) Palette.Rope else Palette.Fog)
            }
            IconButton(onClick = { onMove(1) }, enabled = !isLast) {
                Icon(AppIcons.ArrowDown, contentDescription = "${Strings.moveDown}: ${day.name}", tint = if (isLast) Palette.Rope else Palette.Fog)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(AppIcons.MoreVert, contentDescription = "${Strings.moreOptions}: ${day.name}", tint = Palette.Fog)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(Strings.edit) }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text(Strings.removeFromSplit) }, onClick = { menu = false; onRemove() })
                }
            }
        }
    }
}

@Composable
private fun AddDaysDialog(
    routines: List<RoutineSummary>,
    onNewRoutine: () -> Unit,
    onAdd: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosen by remember { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.addDay) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(routines, key = { it.id }) { routine ->
                    CheckRow(routine.name, routine.id in chosen) { on -> chosen = if (on) chosen + routine.id else chosen - routine.id }
                }
                item(key = "new") { TextButton(onClick = onNewRoutine, contentPadding = PaddingValues()) { Text(Strings.newRoutine) } }
            }
        },
        confirmButton = {
            EditDialogButtons(onSave = { onAdd(chosen) }, onDismiss = onDismiss, saveEnabled = chosen.isNotEmpty(), saveLabel = Strings.add)
        },
    )
}

@Composable
private fun DeleteSplitDialog(split: Split, onDelete: (withRoutines: Boolean) -> Unit, onDismiss: () -> Unit) {
    var withRoutines by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.deleteSplitTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(Strings.deleteSplitText)
                if (split.days.isNotEmpty()) CheckRow(Strings.deleteSplitRoutines(split.days.size), withRoutines) { withRoutines = it }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                TextButton(onClick = onDismiss) { Text(Strings.cancel) }
                TextButton(onClick = { onDelete(withRoutines) }) { Text(Strings.delete, color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
