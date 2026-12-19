package com.odyssey.fitnessapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.domain.Rir
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.TabularNumbers

/** How close to failure: red 0-1, ochre 2-3, green 4-5, blue 6+. The number is always in the bubble too. */
fun rirColor(rir: Int): Color = when {
    rir <= 1 -> Palette.Blood
    rir <= 3 -> Palette.Ochre
    rir <= 5 -> Palette.Laurel
    else -> Palette.Aegean
}

/** The reps in reserve of a set, as a small filled bubble. */
@Composable
fun RirBubble(rir: Int, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .background(rirColor(rir), CircleShape)
            .clearAndSetSemantics { contentDescription = Strings.rirDescription(rir) },
    ) {
        Text(Rir.label(rir), style = MaterialTheme.typography.labelMedium.merge(TabularNumbers), color = Palette.Abyss, maxLines = 1)
    }
}

/**
 * One row of bubbles, 0 to 6+. The chosen one gets a marble ring; tapping it again clears the
 * answer. Each is a 48dp-high target sharing the row's width, so seven fit on a narrow phone.
 */
@Composable
fun RirPicker(selected: Int?, onSelect: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth().selectableGroup()) {
        Rir.VALUES.forEach { rir ->
            val chosen = rir == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .selectable(selected = chosen, role = Role.RadioButton) {
                        haptics.tick()
                        onSelect(if (chosen) null else rir)
                    }
                    .semantics { contentDescription = Strings.rirDescription(rir) },
            ) {
                RirBubble(
                    rir,
                    Modifier.then(if (chosen) Modifier.border(2.dp, Palette.Marble, CircleShape) else Modifier),
                    size = 32.dp,
                )
            }
        }
    }
}
