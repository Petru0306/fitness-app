package com.odyssey.fitnessapp.ui.workout

import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.ui.components.MuscleDistribution
import com.odyssey.fitnessapp.data.health.HealthRepository
import com.odyssey.fitnessapp.data.repository.BodyWeightRepository
import com.odyssey.fitnessapp.data.repository.TrainingProfileRepository
import com.odyssey.fitnessapp.domain.formatWhole
import com.odyssey.fitnessapp.domain.MuscleLoad
import com.odyssey.fitnessapp.domain.WorkoutEnergy
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.domain.Tale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.odyssey.fitnessapp.domain.Canto
import com.odyssey.fitnessapp.ui.components.CantoScene
import com.odyssey.fitnessapp.ui.components.LaurelWreath
import com.odyssey.fitnessapp.ui.theme.OdysseyType
import com.odyssey.fitnessapp.ui.theme.Radius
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
import com.odyssey.fitnessapp.ui.components.StatDivider
import com.odyssey.fitnessapp.ui.components.StatTile
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import androidx.compose.foundation.layout.IntrinsicSize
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
    val tale: Tale?,
    val sex: Sex?,
)

/** Calories of a workout: what the watch measured, else our estimate, else why there is none. */
sealed interface Energy {
    data class Measured(val kcalX100: Long) : Energy
    data class Estimated(val kcal: IntRange) : Energy
    data object NeedsWeight : Energy
}

class WorkoutSummaryViewModel(
    sessionId: String,
    workouts: WorkoutRepository,
    profile: ProfileRepository,
    trainingProfiles: TrainingProfileRepository,
    bodyWeight: BodyWeightRepository,
    health: HealthRepository,
) : ViewModel() {
    private val workout = workouts.observeWorkout(sessionId).filterNotNull()

    /** The watch may deliver its data later: read again whenever access changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val energy: StateFlow<Energy?> = combine(workout, health.accessChanges) { w, _ -> w }
        .mapLatest { w ->
            val end = w.endedAt ?: return@mapLatest null
            val sets = w.exercises.sumOf { it.workingSets() }
            val measured = health.activeCaloriesDuringX100(w.startedAt, end)?.takeIf { it > 0 }
            val weight = bodyWeight.weightOn(workouts.dayOf(w.startedAt))
            when {
                measured != null -> Energy.Measured(measured)
                sets == 0 -> null
                weight == null -> Energy.NeedsWeight
                else -> WorkoutEnergy.estimate(weight, end - w.startedAt, sets)?.let(Energy::Estimated)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val summary: StateFlow<WorkoutSummary?> = combine(
        workout,
        workouts.observeFinishedCount(),
        profile.observeWeightUnit(),
        flow { emit(workouts.records(sessionId)) },
        trainingProfiles.observe(),
    ) { workout, finished, unit, records, training ->
        val working = workout.exercises.flatMap { e -> e.sets.filter { !it.warmup } }
        val volume = working.sumOf { it.weightMilli * it.reps }
        WorkoutSummary(
            workout = workout,
            workingSets = working.size,
            volumeMilli = volume,
            records = records,
            journey = Journey(finished),
            unit = unit,
            tale = workouts.tale(sessionId, volume, workout.countedReps()),
            sex = training?.sex,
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
    val energy by viewModel.energy.collectAsStateWithLifecycle()
    val s = summary ?: run {
        Loading()
        return
    }
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        delay(Motion.SLOW.toLong())
        if (s.records.isNotEmpty() || s.journey.justReached != null) haptics.celebrate() else haptics.confirm()
    }
    // Sections arrive one after another, once — or all at once under reduced motion.
    val reducedMotion = LocalReducedMotion.current
    var shown by remember { mutableStateOf(if (reducedMotion) SECTIONS else 0) }
    LaunchedEffect(Unit) {
        while (shown < SECTIONS) {
            shown++
            delay(Motion.FAST.toLong())
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.screen),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Spacer(Modifier.height(Space.lg))
                Reveal(shown >= 1) { CantoCard(s) }
                Reveal(shown >= 2) {
                    // The same stat strip as in Progress and the workout's page in the history.
                    OdysseyCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                            val duration = (s.workout.endedAt ?: s.workout.startedAt) - s.workout.startedAt
                            StatTile(duration.humanize(), Strings.duration, Modifier.weight(1f))
                            StatDivider()
                            StatTile(CountUp(s.workingSets.toLong()).toString(), Strings.workingSetsLabel, Modifier.weight(1f))
                            StatDivider()
                            StatTile(
                                groupThousands(CountUp(s.unit.fromMilli(s.volumeMilli) / 100)),
                                Strings.volume,
                                Modifier.weight(1f),
                                unit = s.unit.label,
                            )
                        }
                        s.tale?.let {
                            Text(
                                Strings.tale(it),
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = Space.sm),
                            )
                        }
                        energy?.let { EnergyLine(it) }
                    }
                }
                Reveal(shown >= 3) { Records(s.records, s.unit) }
                val muscles = remember(s.workout) { s.workout.muscleLoad() }
                if (!muscles.isEmpty) Reveal(shown >= 4) {
                    Column {
                        SectionHeader(Strings.musclesToday)
                        OdysseyCard(Modifier.fillMaxWidth()) { MuscleDistribution(muscles, MuscleLoad.Scale.WORKOUT, s.sex) }
                    }
                }
                Reveal(shown >= 5) {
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
            PrimaryButton(
                Strings.backToPort,
                onDone,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.md),
            )
        }
    }
}

/**
 * The canto: a vase panel — black figures on clay — over its number in Roman numerals and a
 * closing line, then what was trained and when.
 */
@Composable
private fun CantoCard(s: WorkoutSummary) {
    val number = s.journey.workouts.coerceAtLeast(1)
    Surface(
        color = Palette.Terracotta,
        shape = RoundedCornerShape(Radius.xl),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MeanderBand(color = Palette.Abyss, height = 12.dp)
            CantoScene(Modifier.fillMaxWidth().aspectRatio(350f / 150f))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(start = Space.md, end = Space.md, bottom = Space.md).fillMaxWidth()
                    .background(Palette.Abyss, RoundedCornerShape(Radius.lg))
                    .padding(horizontal = Space.lg, vertical = Space.md),
            ) {
                Text(Strings.canto.uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.Bronze)
                Text(
                    Canto.roman(number),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = OdysseyType.numeralSize, lineHeight = OdysseyType.numeralLine, letterSpacing = OdysseyType.numeralTracking),
                    color = Palette.BronzeLight,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    Strings.cantoVerses[Canto.verseIndex(number, Strings.cantoVerses.size)],
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Space.sm))
                Text(
                    (s.workout.routineName ?: Strings.freeWorkout) + " · " + s.workout.startedAt.shortDate(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Calories under the numbers: a range when estimated, one number only when a watch measured it. */
@Composable
private fun EnergyLine(energy: Energy) {
    HorizontalDivider(Modifier.padding(vertical = Space.sm), color = Odyssey.hairline)
    val (value, note) = when (energy) {
        is Energy.Measured -> "${formatWhole(energy.kcalX100)} ${Strings.kcal}" to Strings.energyMeasured
        is Energy.Estimated -> Strings.energyRange(energy.kcal) to Strings.energyEstimated
        Energy.NeedsWeight -> null to Strings.energyNeedsWeight
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(Strings.workoutEnergy, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = MaterialTheme.typography.titleSmall.merge(TabularNumbers))
    }
    Text(
        note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Space.xxs),
    )
}

@Composable
private fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.SLOW)) + slideInVertically(tween(Motion.SLOW, easing = Motion.Settle)) { it / 6 },
    ) { content() }
}

/** How many sections the summary reveals in turn: canto, numbers, records, muscles, voyage. */
private const val SECTIONS = 5

/** A number that counts up from zero once, quickly; already there under reduced motion. */
@Composable
private fun CountUp(target: Long): Long {
    if (LocalReducedMotion.current) return target
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) { value.animateTo(target.toFloat(), tween(Motion.SLOW * 3, easing = Motion.Settle)) }
    return value.value.toLong()
}

@Composable
private fun Records(records: List<SessionRecord>, unit: WeightUnit) {
    // The same section label whether or not there are records (it used to switch to a bronze line
    // of its own above the card); the laurel and "kleos" are the hero card's overline, the one place
    // bronze capitals belong.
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
        OdysseyCard(Modifier.fillMaxWidth(), hero = true) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = Space.sm)) {
                LaurelWreath(Modifier.size(width = 24.dp, height = 22.dp), color = Palette.BronzeLight)
                Spacer(Modifier.width(Space.xs))
                Column {
                    Text(Strings.newKleos(records.size).uppercase(), style = MaterialTheme.typography.labelSmall, color = Palette.BronzeLight)
                    Text(Strings.kleosMeaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            records.forEachIndexed { index, record ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = Space.sm), color = Odyssey.hairline)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(record.exerciseName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            Strings.recordLine(
                                unit.format(record.weightMilli),
                                record.reps,
                                unit.formatDerived(record.estimatedMilli),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        Strings.recordGain(unit.formatDerived(record.previousMilli)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
