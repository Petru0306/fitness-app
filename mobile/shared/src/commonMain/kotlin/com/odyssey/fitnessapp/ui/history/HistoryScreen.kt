package com.odyssey.fitnessapp.ui.history

import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.HistoryEntry
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.longDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HistoryViewModel(workouts: WorkoutRepository, profile: ProfileRepository) : ViewModel() {
    val entries: StateFlow<List<HistoryEntry>?> = workouts.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(Strings.workoutHistory) }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        when (val list = entries) {
            null -> Loading(Modifier.padding(padding))
            else -> if (list.isEmpty()) {
                EmptyState(Strings.noHistory, Modifier.padding(padding), title = Strings.noHistoryTitle, art = AppIcons.History)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    items(list, key = { it.id }) { entry -> HistoryCard(entry, unit, onClick = { onOpen(entry.id) }) }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(entry: HistoryEntry, unit: WeightUnit, onClick: () -> Unit) {
    OdysseyCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues()) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Text(entry.routineName ?: Strings.freeWorkout, style = MaterialTheme.typography.titleMedium)
            Text(entry.startedAt.longDateTime(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Text((entry.endedAt - entry.startedAt).humanize(), style = MaterialTheme.typography.bodyMedium)
                Text(Strings.workingSets(entry.workingSets), style = MaterialTheme.typography.bodyMedium)
                Text("${Strings.volume}: ${unit.format(entry.volumeMilli)}", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                entry.exerciseNames.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
