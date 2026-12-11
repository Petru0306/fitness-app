package com.odyssey.fitnessapp.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.ProfileRepository
import com.odyssey.fitnessapp.data.repository.SessionRecord
import com.odyssey.fitnessapp.data.repository.Workout
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.domain.WeightUnit
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.MeanderBand
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.components.PrimaryButton
import com.odyssey.fitnessapp.ui.components.SectionHeader
import com.odyssey.fitnessapp.ui.components.groupThousands
import com.odyssey.fitnessapp.ui.components.humanize
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.components.shortDate
import com.odyssey.fitnessapp.ui.progress.JourneyProgress
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

data class WorkoutSummary(
    val workout: Workout,
    val workingSets: Int,
    val volumeMilli: Long,
    val records: List<SessionRecord>,
    val journey: Journey,
    val unit: WeightUnit,
)

class WorkoutSummaryViewModel(
    sessionId: String,
    workouts: WorkoutRepository,
    profile: ProfileRepository,
) : ViewModel() {
    val summary: StateFlow<WorkoutSummary?> = combine(
        workouts.observeWorkout(sessionId).filterNotNull(),
        workouts.observeFinishedCount(),
        profile.observeWeightUnit(),
        flow { emit(workouts.records(sessionId)) },
    ) { workout, finished, unit, records ->
        val working = workout.exercises.flatMap { e -> e.sets.filter { !it.warmup } }
        WorkoutSummary(
            workout = workout,
            workingSets = working.size,
            volumeMilli = working.sumOf { it.weightMilli * it.reps },
            records = records,
            journey = Journey(finished),
            unit = unit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * After the last set: what was done, in big numbers that count up; the records, if any; and how
 * far the voyage went — with the new stage announced when this workout reached one.
 */
@Composable
fun WorkoutSummaryScreen(viewModel: WorkoutSummaryViewModel, onDone: () -> Unit) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val s = summary ?: run {
        Loading()
        return
    }
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        delay(Motion.SLOW.toLong())
        if (s.records.isNotEmpty() || s.journey.justReached != null) haptics.celebrate() else haptics.confirm()
    }
    // Sections arrive one after another, once.
    var shown by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        repeat(4) {
            shown = it + 1
            delay(120)
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Spacer(Modifier.height(Space.lg))
                Reveal(shown >= 1) {
                    Column {
                        Text(
                            Strings.workoutDone.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(s.workout.routineName ?: Strings.freeWorkout, style = MaterialTheme.typography.displaySmall)
                        Text(
                            s.workout.startedAt.shortDate(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Space.md))
                        MeanderBand(color = Palette.BronzeDeep.copy(alpha = 0.6f), height = 8.dp)
                    }
                }
                Reveal(shown >= 2) {
                    OdysseyCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            val duration = (s.workout.endedAt ?: s.workout.startedAt) - s.workout.startedAt
                            BigStat(duration.humanize(), Strings.duration, Modifier.weight(1f))
                            BigStat(CountUp(s.workingSets.toLong()).toString(), Strings.workingSetsLabel, Modifier.weight(1f))
                            BigStat(
                                groupThousands(CountUp(s.unit.fromMilli(s.volumeMilli) / 100)),
                                "${Strings.volume} (${s.unit.label})",
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
                Reveal(shown >= 3) { Records(s.records, s.unit) }
                Reveal(shown >= 4) {
                    Column {
                        SectionHeader(Strings.journey)
                        val reached = s.journey.justReached
                        OdysseyCard(Modifier.fillMaxWidth(), hero = reached != null) {
                            if (reached != null) {
                                Text(
                                    Strings.stageReached.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(Strings.stageName(reached.key), style = MaterialTheme.typography.titleLarge)
                                Text(
                                    Strings.stageText(reached.key),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = Space.xxs, bottom = Space.md),
                                )
                            }
                            JourneyProgress(s.journey)
                        }
                    }
                }
                Spacer(Modifier.height(Space.md))
            }
            PrimaryButton(Strings.done, onDone, modifier = Modifier.fillMaxWidth().padding(Space.md))
        }
    }
}

@Composable
private fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.SLOW)) + slideInVertically(tween(Motion.SLOW, easing = Motion.Settle)) { it / 6 },
    ) { content() }
}

/** A number that counts up from zero once, quickly. */
@Composable
private fun CountUp(target: Long): Long {
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) { value.animateTo(target.toFloat(), tween(Motion.SLOW * 3, easing = Motion.Settle)) }
    return value.value.toLong()
}

@Composable
private fun BigStat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(TextStyle(fontFeatureSettings = "tnum")))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Records(records: List<SessionRecord>, unit: WeightUnit) {
    Column {
        SectionHeader(Strings.newRecords)
        if (records.isEmpty()) {
            Text(
                Strings.noRecordsYet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        OdysseyCard(Modifier.fillMaxWidth()) {
            records.forEachIndexed { index, record ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = Space.sm), color = Odyssey.hairline)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Trophy, contentDescription = null, tint = Palette.Bronze, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(Space.sm))
                    Column(Modifier.weight(1f)) {
                        Text(record.exerciseName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            Strings.recordLine(
                                unit.format(record.weightMilli),
                                record.reps,
                                unit.format(record.estimatedMilli),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        Strings.recordGain(unit.format(record.previousMilli)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
