package com.odyssey.fitnessapp.ui.library

import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.data.repository.RecordType
import androidx.compose.foundation.layout.PaddingValues
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Alignment
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.exerciseOverline
import androidx.compose.ui.text.style.TextOverflow
import com.odyssey.fitnessapp.ui.theme.Odyssey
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
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.domain.AreaLoad
import com.odyssey.fitnessapp.domain.BodyArea
import kotlinx.coroutines.flow.combine
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.AreaWarning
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
    trainingProfiles: TrainingProfileRepository,
) : ViewModel() {
    val detail: StateFlow<ExerciseDetail?> = exercises.observeDetail(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The areas the user wants to spare that this exercise loads. */
    val strainedAreas: StateFlow<List<BodyArea>> =
        combine(exercises.observeDetail(exerciseId), trainingProfiles.observeAreasToAvoid()) { detail, avoided ->
            val guide = detail?.guide ?: return@combine emptyList()
            AreaLoad.of(guide.primaryMuscles, guide.secondaryMuscles, guide.category).filter { it in avoided }.sorted()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
    val strained by viewModel.strainedAreas.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                // The name with what it works and its kind right under it ("Spate · Strongman"):
                // the group used to float alone over the picture, without saying what it was.
                title = {
                    Column {
                        Text(detail?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        detail?.let { exerciseOverline(it.muscleGroupName, it.guide?.category) }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        val d = detail
        if (d == null) {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        // One column on the screen keyline: the guide, the recommendation, then two labelled
        // sections — records and recent history — each one card of rows split by hairlines (like the
        // settings and navigation lists elsewhere). The muscle group is under the name, in the bar.
        LazyColumn(
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = Space.section),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            d.guide?.let { guide -> item(key = "guide") { ExerciseGuideContent(d.name, guide) } }
            if (strained.isNotEmpty()) item(key = "areas") { AreaWarning(strained) }
            item(key = "recommendation") { RecommendationCard(d.profile) }
            item(key = "records-header") { SectionHeader(Strings.records, Modifier.padding(top = Space.sm)) }
            item(key = "records") {
                if (d.records.isEmpty()) {
                    Text(Strings.noRecords, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                        d.records.forEachIndexed { index, record ->
                            if (index > 0) HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(horizontal = Space.md))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(Strings.recordLabel(record.type), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        record.achievedAt.shortDate(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    // Volume is weight x reps, so it converts like a weight. Only the
                                    // heaviest weight was lifted as is; the 1RM and volume are derived.
                                    if (record.type == RecordType.MAX_WEIGHT) unit.format(record.valueMilli)
                                    else unit.formatDerived(record.valueMilli),
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumbers),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            item(key = "history-header") { SectionHeader(Strings.recentHistory, Modifier.padding(top = Space.sm)) }
            item(key = "history") {
                when (val h = history) {
                    null -> Loading(cards = 1, padding = 0.dp)
                    else -> if (h.isEmpty()) {
                        EmptyState(Strings.noExerciseHistory)
                    } else {
                        OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                            h.forEachIndexed { index, performance ->
                                if (index > 0) HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(horizontal = Space.md))
                                Column(Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.sm)) {
                                    Text(performance.startedAt.shortDate(), style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        formatSets(performance.sets, unit),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
