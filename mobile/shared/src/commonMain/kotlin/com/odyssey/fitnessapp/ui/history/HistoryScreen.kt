package com.odyssey.fitnessapp.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.HistoryEntry
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.CalendarMonth
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.EmptyState
import com.odyssey.fitnessapp.ui.components.FieldCaption
import com.odyssey.fitnessapp.ui.components.GroupHeader
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.groupThousands
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.longDateTime
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration

class HistoryViewModel(workouts: WorkoutRepository, profile: ProfileRepository) : ViewModel() {
    val entries: StateFlow<List<HistoryEntry>?> = workouts.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = profile.observeWeightUnit()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
                val zone = remember { TimeZone.currentSystemDefault() }
                val currentYear = remember { Clock.System.todayIn(zone).year }
                // Newest first (as the list comes), grouped by calendar month: "Decembrie", … "Decembrie 2025".
                val months = remember(list) {
                    list.groupBy { entry -> CalendarMonth.of(entry.startedAt.toLocalDateTime(zone).date) }
                }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = Space.md),
                    modifier = Modifier.fillMaxSize().padding(padding),
                ) {
                    months.forEach { (month, inMonth) ->
                        stickyHeader(key = "month-${month.year}-${month.month}") {
                            GroupHeader(
                                Strings.monthTitle(month.year, month.month, currentYear),
                                sticky = true,
                                padding = PaddingValues(horizontal = Space.screen, vertical = Space.xs),
                            )
                        }
                        items(inMonth, key = { it.id }) { entry ->
                            HistoryCard(
                                entry,
                                unit,
                                onClick = { onOpen(entry.id) },
                                // Space.sm between cards, as everywhere: half of it above and below each.
                                modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.sm / 2),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One finished workout: when (a grey caption), what (the routine, the card's title), how much
 * (duration · sets · volume, in even digits) and, quietest, the exercises — at most two lines.
 */
@Composable
private fun HistoryCard(entry: HistoryEntry, unit: WeightUnit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OdysseyCard(modifier.fillMaxWidth(), onClick = onClick) {
        FieldCaption(entry.startedAt.longDateTime())
        Text(
            entry.routineName ?: Strings.freeWorkout,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.xxs),
        )
        Text(
            workoutStats(entry.endedAt - entry.startedAt, entry.workingSets, entry.volumeMilli, unit),
            style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Space.xs),
        )
        if (entry.exerciseNames.isNotEmpty()) {
            Text(
                entry.exerciseNames.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Space.xxs),
            )
        }
    }
}

/** "42 min  ·  12 seturi  ·  4 250 kg": the numbers of a workout on one line. */
private fun workoutStats(duration: Duration, workingSets: Long, volumeMilli: Long, unit: WeightUnit): String =
    listOf(duration.humanize(), Strings.workingSets(workingSets), volumeText(volumeMilli, unit)).joinToString("  ·  ")

/** A workout's volume in whole units, thousands grouped: "4 250 kg". */
private fun volumeText(volumeMilli: Long, unit: WeightUnit): String =
    "${groupThousands(unit.fromMilli(volumeMilli) / 100)} ${unit.label}"
