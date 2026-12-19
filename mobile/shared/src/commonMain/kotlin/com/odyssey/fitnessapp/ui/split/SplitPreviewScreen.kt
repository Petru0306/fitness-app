package com.odyssey.fitnessapp.ui.split

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.SplitRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.sync.SyncCoordinator
import com.odyssey.fitnessapp.domain.AreaLoad
import com.odyssey.fitnessapp.domain.BodyArea
import com.odyssey.fitnessapp.domain.PlannedDay
import com.odyssey.fitnessapp.domain.PlannedExercise
import com.odyssey.fitnessapp.domain.PlannedSplit
import com.odyssey.fitnessapp.domain.SplitTemplate
import com.odyssey.fitnessapp.domain.TrainingProfile
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.Note
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SplitPreview(val plan: PlannedSplit, val profile: TrainingProfile?, val avoided: Set<BodyArea>)

class SplitPreviewViewModel(
    val template: SplitTemplate,
    private val splits: SplitRepository,
    profiles: TrainingProfileRepository,
    private val sync: SyncCoordinator,
) : ViewModel() {
    val state: StateFlow<SplitPreview?> =
        combine(splits.observePlan(template), profiles.observe(), profiles.observeAreasToAvoid(), ::SplitPreview)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    fun adopt(onDone: () -> Unit) {
        val plan = state.value?.plan ?: return
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            splits.adopt(plan, Strings.splitName(template.key))
            sync.requestSync()
            onDone()
        }
    }
}

/** A ready-made split as it would be copied: already fitted to the user, every set and rep range shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitPreviewScreen(viewModel: SplitPreviewViewModel, onAdopted: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(Strings.splitName(viewModel.template.key)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val s = state
        if (s == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                contentPadding = PaddingValues(start = Space.screen, end = Space.screen, bottom = Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
                modifier = Modifier.weight(1f),
            ) {
                item(key = "intro") {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(Strings.splitNote(viewModel.template.key), style = MaterialTheme.typography.bodyMedium)
                        Note(Strings.splitFitted(s.profile))
                        if (!s.plan.fits) {
                            Text(Strings.splitDoesNotFit, style = MaterialTheme.typography.bodySmall, color = Odyssey.warning)
                        }
                    }
                }
                itemsIndexed(s.plan.days) { index, day -> DayCard(index + 1, day, s.avoided) }
                item(key = "outro") { Note(Strings.splitCopyNote) }
            }
            // Always in reach: the list above is several screens long.
            PrimaryButton(
                Strings.useSplit,
                onClick = { viewModel.adopt(onAdopted) },
                enabled = s.plan.days.isNotEmpty(),
                loading = saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.sm),
            )
        }
    }
}

@Composable
private fun DayCard(number: Int, day: PlannedDay, avoided: Set<BodyArea>) {
    OdysseyCard(Modifier.fillMaxWidth()) {
        Text(Strings.splitDay(number), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(day.name, style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs), modifier = Modifier.padding(top = Space.sm)) {
            day.exercises.forEach { ExerciseLine(it, avoided) }
        }
        if (day.skipped > 0) Note(Strings.splitSkipped(day.skipped), Modifier.padding(top = Space.sm))
    }
}

@Composable
private fun ExerciseLine(planned: PlannedExercise, avoided: Set<BodyArea>) {
    val exercise = planned.exercise
    val loads = AreaLoad.of(exercise.primaryMuscles, exercise.secondaryMuscles, exercise.category).filter { it in avoided }.sorted()
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(exercise.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).alignByBaseline())
            Text(
                Strings.setsByReps(planned),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alignByBaseline(),
            )
        }
        if (loads.isNotEmpty()) {
            Text(Strings.areaWarningTitle(loads), style = MaterialTheme.typography.bodySmall, color = Odyssey.warning)
        }
    }
}
