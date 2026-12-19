package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.domain.MuscleLoad
import com.odyssey.fitnessapp.domain.Sex
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers

/** Clay that gets hotter with the work; 0 = not worked. */
private fun heat(level: Int): Color = when (level) {
    0 -> Palette.Stone
    1 -> Palette.TerracottaDeep
    2 -> Palette.Terracotta
    3 -> Palette.TerracottaLight
    else -> Palette.TerracottaPale
}

/** The gap between the two figures, in their own units. */
private const val GAP = 16f
private const val PAIR_WIDTH = WarriorShapes.WIDTH * 2 + GAP

/** The warrior, front and back, with the worked muscles in clay. The words are in [description]. */
@Composable
fun WarriorPair(
    load: MuscleLoad,
    scale: MuscleLoad.Scale,
    sex: Sex?,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val front = WarriorShapes.front(sex)
    val back = WarriorShapes.back(sex)
    Canvas(modifier.described(description)) {
        inViewBox(PAIR_WIDTH, WarriorShapes.HEIGHT) {
            warrior(front, load, scale)
            translate(left = WarriorShapes.WIDTH + GAP) { warrior(back, load, scale) }
        }
    }
}

private fun DrawScope.warrior(figure: WarriorShapes.Figure, load: MuscleLoad, scale: MuscleLoad.Scale) {
    drawPath(figure.body, Palette.Rope)
    figure.muscles.forEach { (muscle, path) -> drawPath(path, heat(load.level(muscle, scale))) }
    if (figure.eyes == null) {
        drawPath(figure.helmet, Palette.Bronze)
        drawPath(figure.crest, Palette.BronzeDeep)
    } else {
        drawPath(figure.crest, Palette.BronzeDeep)
        drawPath(figure.helmet, Palette.Bronze)
        drawPath(figure.eyes, Palette.Abyss)
    }
}

/** The figures, what their colours mean, and the sets per muscle in numbers. */
@Composable
fun MuscleDistribution(load: MuscleLoad, scale: MuscleLoad.Scale, sex: Sex?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        WarriorPair(
            load, scale, sex,
            Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(PAIR_WIDTH / WarriorShapes.HEIGHT),
            description = Strings.warrior,
        )
        if (load.isEmpty) return@Column
        Legend(scale)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            load.ranked.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (muscle, half) -> MuscleSets(muscle, half, load.level(muscle, scale), Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text(
            Strings.muscleSetsNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MuscleSets(muscle: String, halfSets: Int, level: Int, modifier: Modifier = Modifier) {
    val name = Strings.muscle(muscle)
    val sets = Strings.halfSets(halfSets)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clearAndSetSemantics { contentDescription = "$name: $sets ${Strings.sets.lowercase()}" },
    ) {
        Dot(level)
        Spacer(Modifier.width(Space.xs))
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(sets, style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Dot(level: Int) = Box(Modifier.size(10.dp).background(heat(level), CircleShape))

/** "1–4 · 5–9 · 10–14 · 15+" sets, each with its colour. */
@Composable
private fun Legend(scale: MuscleLoad.Scale) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics {},
    ) {
        FieldCaption(Strings.sets)
        scale.sets.forEachIndexed { i, from ->
            val to = scale.sets.getOrNull(i + 1)?.minus(1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Dot(i + 1)
                Text(
                    if (to == null) "$from+" else Strings.range(from, to),
                    style = MaterialTheme.typography.bodySmall.merge(TabularNumbers),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** What the workout in progress has trained so far. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuscleSheet(load: MuscleLoad, sex: Sex?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Hull,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen)
                .padding(bottom = Space.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Text(Strings.musclesSoFar, style = MaterialTheme.typography.titleLarge)
            if (load.isEmpty) {
                Text(Strings.musclesSoFarEmpty, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MuscleDistribution(load, MuscleLoad.Scale.WORKOUT, sex)
        }
    }
}
