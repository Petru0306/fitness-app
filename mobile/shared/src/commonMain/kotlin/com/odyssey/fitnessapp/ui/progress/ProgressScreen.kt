package com.odyssey.fitnessapp.ui.progress

import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.odyssey.fitnessapp.ui.components.dayLabel
import com.odyssey.fitnessapp.data.health.RestingHeartRate
import com.odyssey.fitnessapp.data.health.HealthRepository
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import com.odyssey.fitnessapp.ui.theme.OdysseyType
import com.odyssey.fitnessapp.ui.theme.Palette
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.NutritionRepository
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.MuscleLoad
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.ui.components.MuscleDistribution
import com.odyssey.fitnessapp.domain.TrainingCalendar
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.StatDivider
import com.odyssey.fitnessapp.ui.components.StatTile
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProgressViewModel(
    private val workouts: WorkoutRepository,
    nutrition: NutritionRepository,
    profile: ProfileRepository,
    health: HealthRepository,
    trainingProfiles: TrainingProfileRepository,
) : ViewModel() {
    /** This week's work per muscle, and whose figure shows it. */
    val muscles: StateFlow<Pair<MuscleLoad, Sex?>?> =
        combine(workouts.observeWeekMuscles(), trainingProfiles.observe()) { load, profile -> load to profile?.sex }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val month: StateFlow<CalendarState?> = calendarState(workouts, nutrition, profile)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val journey: StateFlow<Journey?> = workouts.observeFinishedCount().map { Journey(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val calendar: StateFlow<TrainingCalendar?> = workouts.observeWorkoutDays()
        .map { TrainingCalendar(it, workouts.today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** From the health store; null when not connected or nothing measured in the last 30 days. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val restingHeartRate: StateFlow<RestingHeartRate?> = health.accessChanges
        .mapLatest { health.latestRestingHeartRate() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun today() = workouts.today()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
    viewModel: ProgressViewModel,
    onOpenHistory: () -> Unit,
    onOpenBodyWeight: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenJourney: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    val month by viewModel.month.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val journey by viewModel.journey.collectAsStateWithLifecycle()
    val muscles by viewModel.muscles.collectAsStateWithLifecycle()
    val resting by viewModel.restingHeartRate.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(Strings.progress) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.screen),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Spacer(Modifier.height(Space.xxs))
            if (calendar == null || journey == null || month == null) {
                Loading(cards = 2, padding = 0.dp)
            }
            journey?.let { j ->
                OdysseyCard(Modifier.fillMaxWidth(), onClick = onOpenJourney, hero = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            Strings.journeyTitle.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(Space.xs))
                    JourneyProgress(j)
                }
            }
            val c = calendar
            val m = month
            if (c != null && m != null) {
                CalendarMonthCard(m, onOpenCalendar, onOpenSession, header = { StreakRow(c) })
            }
            muscles?.let { (load, sex) ->
                OdysseyCard(Modifier.fillMaxWidth()) {
                    Text(Strings.musclesThisWeek, style = MaterialTheme.typography.titleSmall)
                    if (load.isEmpty) {
                        Text(
                            Strings.musclesThisWeekEmpty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Space.xxs),
                        )
                    }
                    MuscleDistribution(load, MuscleLoad.Scale.WEEK, sex, Modifier.padding(top = Space.md))
                }
            }
            OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Space.xxs)) {
                NavRow(AppIcons.History, Strings.workoutHistory, onOpenHistory)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.TrendingUp, Strings.bodyWeight, onOpenBodyWeight)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.Ruler, Strings.measurements, onOpenMeasurements)
                HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(start = 56.dp))
                NavRow(AppIcons.PhotoCamera, Strings.photos, onOpenPhotos)
            }
            resting?.let {
                OdysseyCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Strings.restingHeartRate, style = MaterialTheme.typography.titleSmall)
                            Text(
                                it.day.dayLabel(viewModel.today()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("${it.bpm} ${Strings.bpm}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.md, vertical = Space.sm),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Space.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Streak numbers above the month: weeks in a row with a workout, the longest run, the last 30 days. */
@Composable
private fun StreakRow(calendar: TrainingCalendar) {
    // Three equal columns split by hairlines, the first one (the live streak) in bronze; the
    // explanation is a footnote in the quietest text, after the numbers it explains.
    Column(Modifier.padding(bottom = Space.md)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            StatTile(
                calendar.currentWeekStreak.toString(), Strings.streakWeeks, Modifier.weight(1f),
                accent = calendar.currentWeekStreak > 0, unit = Strings.weeksShort,
            )
            StatDivider()
            StatTile(calendar.longestWeekStreak.toString(), Strings.longestStreak, Modifier.weight(1f), unit = Strings.weeksShort)
            StatDivider()
            val active = calendar.activeDaysInLast(30)
            StatTile(active.toString(), Strings.last30Days, Modifier.weight(1f), unit = Strings.daysWord(active))
        }
        Text(
            Strings.streakHint,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = OdysseyType.captionSize, lineHeight = OdysseyType.captionLine),
            color = Palette.Fog,
            modifier = Modifier.padding(top = Space.sm),
        )
        HorizontalDivider(color = Odyssey.hairline, modifier = Modifier.padding(top = Space.md))
    }
}
