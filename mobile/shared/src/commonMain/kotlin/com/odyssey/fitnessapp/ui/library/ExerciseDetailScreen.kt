package com.odyssey.fitnessapp.ui.library

import com.odyssey.fitnessapp.ui.theme.Space
import androidx.compose.foundation.layout.PaddingValues
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ExerciseDetail
import com.odyssey.fitnessapp.data.repository.ExerciseRepository
import com.odyssey.fitnessapp.data.repository.Performance
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.ExerciseGuideContent
import com.odyssey.fitnessapp.ui.components.RecommendationCard
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.workout.formatSets
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseDetailViewModel(
    exerciseId: String,
    exercises: ExerciseRepository,
    workouts: WorkoutRepository,
    profile: ProfileRepository,
) : ViewModel() {
    val detail: StateFlow<ExerciseDetail?> = exercises.observeDetail(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)

    /** Reloaded whenever the exercise's data changes (e.g. after a sync brings new records). */
    val history: StateFlow<List<Performance>?> = exercises.observeDetail(exerciseId)
        .mapLatest { workouts.recentPerformances(exerciseId, limit = HISTORY_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private companion object {
        const val HISTORY_LIMIT = 20L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(viewModel: ExerciseDetailViewModel, onBack: () -> Unit) {
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(detail?.name ?: "") }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        val d = detail
        if (d == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            d.muscleGroupName?.let { item { Text(Strings.muscleGroup(it), color = MaterialTheme.colorScheme.secondary) } }
            d.guide?.let { guide -> item(key = "guide") { ExerciseGuideContent(d.name, guide) } }
            item(key = "recommendation") { RecommendationCard(d.profile) }
            item { Text(Strings.records, style = MaterialTheme.typography.titleMedium) }
            if (d.records.isEmpty()) {
                item { Text(Strings.noRecords, style = MaterialTheme.typography.bodyMedium) }
            } else {
                items(d.records, key = { it.type.name }) { record ->
                    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(Space.md),
                        ) {
                            Column {
                                Text(Strings.recordLabel(record.type), style = MaterialTheme.typography.bodyLarge)
                                Text(record.achievedAt.shortDate(), style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                // Volume is weight x reps, so it converts like a weight.
                                unit.format(record.valueMilli),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            item { Text(Strings.recentHistory, style = MaterialTheme.typography.titleMedium) }
            when (val h = history) {
                null -> item { Loading() }
                else -> if (h.isEmpty()) {
                    item { EmptyState(Strings.noExerciseHistory) }
                } else {
                    items(h, key = { it.sessionId }) { performance ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(performance.startedAt.shortDate(), style = MaterialTheme.typography.labelLarge)
                            Text(formatSets(performance.sets, unit), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
