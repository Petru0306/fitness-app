package com.odyssey.fitnessapp.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.odyssey.fitnessapp.data.repository.WorkoutRepository
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.domain.JourneyStage
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.components.BackButton
import com.odyssey.fitnessapp.ui.components.Loading
import com.odyssey.fitnessapp.ui.components.MeanderBand
import com.odyssey.fitnessapp.ui.components.OdysseyCard
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.math.PI
import kotlin.math.sin

/**
 * The voyage drawn as a sea route: the fourteen stages as islands on a gentle swell, the part
 * already sailed in bronze, the ship where you are now. Then where you are and what comes next.
 */
@Composable
fun JourneyProgress(journey: Journey, modifier: Modifier = Modifier, showRoute: Boolean = true) {
    val stages = JourneyStage.entries
    // Position along the route in stage units: 0 = Troy, stages.lastIndex = Ithaca.
    val target = run {
        val current = journey.current ?: return@run 0f
        val index = stages.indexOf(current)
        if (journey.home) index.toFloat() else index + journey.progressToNext
    }
    val sailed = remember { Animatable(0f) }
    LaunchedEffect(target) { sailed.animateTo(target, tween(Motion.SLOW * 4, easing = Motion.Settle)) }

    val description = journey.current?.let { Strings.stageName(it.key) } ?: Strings.journeyNotStarted
    Column(modifier) {
        val bronze = Palette.Bronze
        val track = Palette.Stone
        val islandFuture = Palette.Plank
        val ink = Palette.Abyss
        if (showRoute) Canvas(Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = description }) {
            val pad = 8.dp.toPx()
            val stepX = (size.width - 2 * pad) / stages.lastIndex
            val mid = size.height / 2
            val swell = 9.dp.toPx()
            fun point(position: Float) = Offset(pad + position * stepX, mid + sin(position * PI.toFloat() * 0.55f) * swell)

            val samples = 140
            val route = Path()
            val done = Path()
            for (i in 0..samples) {
                val p = stages.lastIndex * i / samples.toFloat()
                val o = point(p)
                if (i == 0) route.moveTo(o.x, o.y) else route.lineTo(o.x, o.y)
                if (p <= sailed.value) {
                    if (i == 0) done.moveTo(o.x, o.y) else done.lineTo(o.x, o.y)
                }
            }
            val end = point(sailed.value)
            done.lineTo(end.x, end.y)
            drawPath(
                route,
                track,
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))),
            )
            drawPath(done, bronze, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            stages.forEachIndexed { index, _ ->
                val o = point(index.toFloat())
                val reached = index <= (journey.current?.let { stages.indexOf(it) } ?: -1)
                val r = if (index == stages.lastIndex) 6.dp.toPx() else 4.dp.toPx()
                drawCircle(if (reached) bronze else islandFuture, r, o)
                if (!reached) drawCircle(track, r, o, style = Stroke(1.dp.toPx()))
            }
            // The ship.
            drawCircle(ink, 9.dp.toPx(), end)
            drawCircle(bronze, 7.dp.toPx(), end)
            val sail = Path().apply {
                moveTo(end.x - 0.5.dp.toPx(), end.y - 4.dp.toPx())
                lineTo(end.x - 0.5.dp.toPx(), end.y + 2.dp.toPx())
                lineTo(end.x - 4.dp.toPx(), end.y + 2.dp.toPx())
                close()
                moveTo(end.x + 0.8.dp.toPx(), end.y - 3.dp.toPx())
                lineTo(end.x + 4.dp.toPx(), end.y + 2.dp.toPx())
                lineTo(end.x + 0.8.dp.toPx(), end.y + 2.dp.toPx())
                close()
            }
            drawPath(sail, ink)
        }
        if (showRoute) Spacer(Modifier.height(Space.xs))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    journey.current?.let { Strings.stageName(it.key) } ?: Strings.stageName(JourneyStage.TROY.key),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        journey.home -> Strings.journeyHome
                        journey.current == null -> Strings.journeyNotStarted
                        else -> Strings.journeyRemaining(journey.remaining, Strings.stageName(journey.next!!.key))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                Strings.stageName(JourneyStage.ITHACA.key),
                style = MaterialTheme.typography.labelMedium,
                color = if (journey.home) Palette.Bronze else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

class JourneyViewModel(workouts: WorkoutRepository) : ViewModel() {
    val journey: StateFlow<Journey?> = workouts.observeFinishedCount().map { Journey(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * The whole voyage as a timeline: stages reached tell their episode; the ones ahead show only
 * their name and how far they are — something to sail towards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JourneyScreen(viewModel: JourneyViewModel, onBack: () -> Unit) {
    val journey by viewModel.journey.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(navigationIcon = { BackButton(onBack) }, title = { Text(Strings.journeyTitle) }) }) { padding ->
        val j = journey ?: run {
            Loading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item {
                Text(
                    Strings.journeyWorkouts(j.workouts).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = Space.xs),
                )
                OdysseyCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues()) {
                    AegeanMap(j, Modifier.fillMaxWidth().aspectRatio(366f / 430f))
                }
                Spacer(Modifier.height(Space.md))
                OdysseyCard(Modifier.fillMaxWidth(), hero = true) { JourneyProgress(j, showRoute = false) }
                Spacer(Modifier.height(Space.lg))
                MeanderBand(height = 8.dp)
                Spacer(Modifier.height(Space.lg))
            }
            items(JourneyStage.entries) { stage -> StageRow(stage, j) }
        }
    }
}

@Composable
private fun StageRow(stage: JourneyStage, journey: Journey) {
    val reached = journey.workouts >= stage.workouts
    val here = journey.current == stage
    val last = stage == JourneyStage.entries.last()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // The rail: a node per stage, joined by a line (bronze where sailed).
        Box(Modifier.width(32.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (!last) {
                val nextReached = journey.workouts >= (JourneyStage.entries.getOrNull(stage.ordinal + 1)?.workouts ?: Int.MAX_VALUE)
                Box(
                    Modifier.padding(top = 20.dp).width(2.dp).fillMaxHeight()
                        .background(if (nextReached) Palette.Bronze else Palette.Rope),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(top = Space.xxs).size(if (here) 24.dp else 16.dp)
                    .background(if (reached) Palette.Bronze else Palette.Abyss, CircleShape)
                    .border(1.5.dp, if (reached) Palette.Bronze else Palette.Stone, CircleShape),
            ) {
                if (here) Icon(AppIcons.Sail, contentDescription = Strings.youAreHere, tint = Palette.Abyss, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(Space.sm))
        Column(Modifier.weight(1f).padding(bottom = Space.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Strings.stageName(stage.key),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    Strings.stageAt(stage.workouts),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (reached) Palette.Bronze else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (reached) {
                Text(
                    Strings.stageText(stage.key),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Space.xxs),
                )
            }
        }
    }
}
