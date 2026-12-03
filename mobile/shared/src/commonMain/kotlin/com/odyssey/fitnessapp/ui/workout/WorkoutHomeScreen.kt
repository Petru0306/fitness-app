package com.odyssey.fitnessapp.ui.workout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.RoutineRepository
import com.odyssey.fitnessapp.data.repository.RoutineSummary
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.Loading
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WorkoutHomeViewModel(
    private val routineRepository: RoutineRepository,
    private val workouts: WorkoutRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val routines: StateFlow<List<RoutineSummary>?> = routineRepository.observeRoutines()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val active: StateFlow<Workout?> = workouts.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Starts (or resumes, if one is in progress) and then opens the workout screen. */
    fun start(routineId: String?, onStarted: () -> Unit) {
        viewModelScope.launch {
            workouts.start(routineId)
            onStarted()
        }
    }

    fun deleteRoutine(id: String) {
        viewModelScope.launch {
            routineRepository.delete(id)
            sync.requestSync()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHomeScreen(
    viewModel: WorkoutHomeViewModel,
    onOpenWorkout: () -> Unit,
    onEditRoutine: (String?) -> Unit,
) {
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<RoutineSummary?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text(Strings.tabWorkout) }) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            val inProgress = active
            item {
                if (inProgress != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWorkout),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(Strings.workoutInProgress, style = MaterialTheme.typography.titleMedium)
                                Text(inProgress.routineName ?: Strings.freeWorkout, style = MaterialTheme.typography.bodyMedium)
                            }
                            Button(onClick = onOpenWorkout) { Text(Strings.resume) }
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = { viewModel.start(null, onOpenWorkout) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(Strings.startEmptyWorkout) }
                }
            }
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Text(Strings.routines, style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = { onEditRoutine(null) }) {
                        Icon(AppIcons.Add, contentDescription = null)
                        Text(Strings.newRoutine, Modifier.padding(start = 4.dp))
                    }
                }
            }
            when (val list = routines) {
                null -> item { Box(Modifier.fillMaxWidth().padding(32.dp)) { Loading() } }
                else -> if (list.isEmpty()) {
                    item { EmptyState(Strings.noRoutines) }
                } else {
                    items(list, key = { it.id }) { routine ->
                        RoutineCard(
                            routine = routine,
                            canStart = inProgress == null,
                            onStart = { viewModel.start(routine.id, onOpenWorkout) },
                            onEdit = { onEditRoutine(routine.id) },
                            onDelete = { deleting = routine },
                        )
                    }
                }
            }
        }
    }
    deleting?.let { routine ->
        ConfirmDialog(
            title = Strings.deleteRoutineTitle,
            text = "${routine.name}: ${Strings.deleteRoutineText}",
            confirmLabel = Strings.delete,
            onConfirm = {
                viewModel.deleteRoutine(routine.id)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RoutineCard(
    routine: RoutineSummary,
    canStart: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onEdit)) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 16.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(routine.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(AppIcons.MoreVert, contentDescription = null) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(Strings.edit) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text(Strings.delete) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text(
                routine.exerciseNames.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp),
            )
            if (canStart) {
                Button(onClick = onStart, modifier = Modifier.padding(top = 12.dp)) { Text(Strings.start) }
            }
        }
    }
}
