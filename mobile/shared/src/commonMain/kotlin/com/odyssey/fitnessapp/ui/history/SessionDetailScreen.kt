package com.odyssey.fitnessapp.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.ConfirmDialog
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.longDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SessionDetailState {
    data object Loading : SessionDetailState
    data object Gone : SessionDetailState
    data class Loaded(val workout: Workout) : SessionDetailState
}

class SessionDetailViewModel(
    private val sessionId: String,
    private val workouts: WorkoutRepository,
    profile: ProfileRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val state: StateFlow<SessionDetailState> = workouts.observeWorkout(sessionId)
        .map { if (it == null) SessionDetailState.Gone else SessionDetailState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionDetailState.Loading)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    fun delete() {
        viewModelScope.launch {
            workouts.delete(sessionId)
            sync.requestSync()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(viewModel: SessionDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    val workout = when (val s = state) {
        SessionDetailState.Loading -> null
        SessionDetailState.Gone -> {
            // Deleted here or by a sync from another device.
            LaunchedEffect(Unit) { onBack() }
            return
        }
        is SessionDetailState.Loaded -> s.workout
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(workout?.let { it.routineName ?: Strings.freeWorkout } ?: "") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (workout != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(AppIcons.Delete, Strings.delete) }
                    }
                },
            )
        },
    ) { padding ->
        if (workout == null) return@Scaffold
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item {
                Column {
                    Text(workout.startedAt.longDateTime(), style = MaterialTheme.typography.bodyMedium)
                    workout.endedAt?.let {
                        Text("${Strings.duration}: ${(it - workout.startedAt).humanize()}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(workout.exercises.filter { it.sets.isNotEmpty() }, key = { it.exerciseId }) { exercise ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                        exercise.sets.forEach { set ->
                            Row {
                                Text(
                                    if (set.warmup) Strings.warmupShort else set.setNumber.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.width(32.dp),
                                )
                                Text("${unit.format(set.weightMilli)} × ${set.reps}")
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = Strings.deleteWorkoutTitle,
            text = Strings.deleteWorkoutText,
            confirmLabel = Strings.delete,
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
