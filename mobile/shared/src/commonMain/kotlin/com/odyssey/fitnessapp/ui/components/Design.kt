package com.odyssey.fitnessapp.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.OdysseyHelmet
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Radius
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.theme.TabularNumbers
import com.odyssey.fitnessapp.ui.theme.classicHelmetSilhouette
import com.odyssey.fitnessapp.ui.theme.odysseyHelmetSilhouette

// ---------------------------------------------------------------- feedback

/** Haptics with a meaning each, so the same event always feels the same. */
class Haptics internal constructor(private val perform: (HapticFeedbackType) -> Unit) {
    /** Something was saved: a set logged, a workout finished. */
    fun confirm() = perform(HapticFeedbackType.Confirm)

    /** A small step: a toggle, a chip, ±15 s. */
    fun tick() = perform(HapticFeedbackType.SegmentTick)

    /** A moment: a personal record, the rest is over. */
    fun celebrate() = perform(HapticFeedbackType.LongPress)

    /** Refused or destructive. */
    fun reject() = perform(HapticFeedbackType.Reject)
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { Haptics(feedback::performHapticFeedback) }
}

@Composable
private fun animatedPressScale(source: MutableInteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(Motion.FAST, easing = Motion.Settle), label = "press")
    return scale
}

// ---------------------------------------------------------------- surfaces

/**
 * The card: a raised plank on the night sea, with a hairline edge. [hero] is the screen's main
 * card: larger corners, a light wash from above and a bronze edge. Clickable when [onClick] is set.
 */
@Composable
fun OdysseyCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    hero: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(Space.md),
    color: Color = Palette.Plank,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (hero) Radius.xl else Radius.lg)
    val border = BorderStroke(1.dp, if (hero) Palette.BronzeDeep.copy(alpha = 0.55f) else Odyssey.hairline)
    val body: @Composable () -> Unit = {
        Column(
            Modifier.then(if (hero) Modifier.background(Odyssey.heroWash) else Modifier).padding(contentPadding),
            content = content,
        )
    }
    if (onClick == null) {
        Surface(modifier, shape = shape, color = color, contentColor = MaterialTheme.colorScheme.onSurface, border = border, content = body)
    } else {
        val source = remember { MutableInteractionSource() }
        val scale = animatedPressScale(source)
        Surface(
            onClick = onClick,
            modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            shape = shape,
            color = color,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            interactionSource = source,
            content = body,
        )
    }
}

/**
 * One row of a list drawn as a single card: rows stacked without gaps share its outline, with
 * rounded corners only on the [first] and [last] and a hairline between them. For lists too long
 * to sit inside one [OdysseyCard], since each row stays an item of its LazyColumn. At least 56dp tall.
 */
@Composable
fun GroupedRow(
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val top = if (first) Radius.lg else 0.dp
    val bottom = if (last) Radius.lg else 0.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(Palette.Plank)
            .drawBehind {
                // The card's whole outline, reaching past the cut sides, of which this row shows its part.
                val line = 1.dp.toPx()
                val radius = Radius.lg.toPx()
                val from = if (first) line / 2 else -2 * radius
                val to = if (last) size.height - line / 2 else size.height + 2 * radius
                drawRoundRect(
                    Odyssey.hairline,
                    topLeft = Offset(line / 2, from),
                    size = Size(size.width - line, to - from),
                    cornerRadius = CornerRadius(radius - line / 2),
                    style = Stroke(line),
                )
                if (!first) {
                    drawLine(Odyssey.hairline, Offset(Space.md.toPx(), 0f), Offset(size.width - Space.md.toPx(), 0f), line)
                }
            }
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = Space.md, vertical = Space.sm),
        content = content,
    )
}

// ---------------------------------------------------------------- labels
//
// One hierarchy of labels for the whole app (titles of screens and cards aside):
//   1. SectionLabel — spaced grey capitals over a section of a screen: "RUTINE", "PREFERINȚE".
//      (SectionHeader is the same label as a full-width row, with an optional action.)
//   2. GroupHeader — bronze, sentence case, heading weight: the groups *inside* one list
//      ("Spate", "Recente", "Alimentele mele", the days of the photo grid); sticky where it scrolls.
//   3. FieldCaption — grey, sentence case, small: the name of a value printed under it
//      ("Mușchi principali" over "Dorsali").
// Bronze capitals are only the overline of a hero card ("CÂNTUL XVI TE AȘTEAPTĂ").

/** Level 1: spaced grey capitals over a section of a screen. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * Level 2: a group inside one list, in bronze. [sticky] paints the screen's background behind it,
 * for a header that pins while the list scrolls under it. [padding] defaults to the screen keyline.
 */
@Composable
fun GroupHeader(
    text: String,
    modifier: Modifier = Modifier,
    sticky: Boolean = false,
    padding: PaddingValues = PaddingValues(start = Space.screen, end = Space.screen, top = Space.sm, bottom = Space.xs),
) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .then(if (sticky) Modifier.background(MaterialTheme.colorScheme.background) else Modifier)
            .padding(padding),
    )
}

/** Level 3: the name of a value, above the value. */
@Composable
fun FieldCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/**
 * A fact, not a filter: a small, quiet pill on the Hull surface — no border, no ripple, not
 * focusable — so it doesn't promise an action the way a chip does.
 */
@Composable
fun InfoTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(Radius.sm))
            .background(Palette.Hull)
            .padding(horizontal = Space.xs, vertical = Space.xxs),
    )
}

/** Spaced capitals above a section ("RUTINE"), with an optional action on the right. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    // The header is as tall as its text, with a little extra room above: it belongs to the section
    // under it, so it sits closer to that than to what comes before (proximity). The action
    // button keeps its 48dp touch target but doesn't make the row taller.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(top = Space.xs),
    ) {
        SectionLabel(title, Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            GhostButton(
                actionLabel,
                onAction,
                Modifier
                    // Shifted by the button's own side padding, so the label ends on the right keyline, like the cards.
                    .offset(x = Space.sm)
                    // Reports no height: centred on the text's line, overflowing it evenly above and below.
                    .layout { measurable, constraints ->
                        val button = measurable.measure(constraints.copy(minHeight = 0))
                        layout(button.width, 0) { button.place(0, -button.height / 2) }
                    },
            )
        }
    }
}

/** A value with its label under it; [accent] paints the value bronze. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, accent: Boolean = false, unit: String? = null) {
    Column(modifier) {
        val color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        // A big number with its unit small beside it, so "11 săpt." stays on one line in a third of a card.
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge.merge(TabularNumbers), color = color, maxLines = 1)
            if (unit != null) {
                Text(
                    " $unit",
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
        }
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The hairline between two [StatTile]s in a row of equal columns (the row needs
 * `height(IntrinsicSize.Min)`); the next stat starts Space.sm after it.
 */
@Composable
fun StatDivider() {
    Box(Modifier.padding(end = Space.sm).fillMaxHeight().padding(vertical = Space.xxs).width(1.dp).background(Odyssey.hairline))
}

// ---------------------------------------------------------------- buttons

/**
 * The screen's main action — one per screen. Bronze, full width by default; [loading] keeps its
 * size and shows progress instead of the label, and ignores taps.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val scale = animatedPressScale(source)
    Button(
        onClick = { if (!loading) { haptics.confirm(); onClick() } },
        enabled = enabled,
        interactionSource = source,
        contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm),
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = Palette.Rope,
            disabledContentColor = Palette.Fog,
        ),
        modifier = modifier.heightIn(min = 52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(Space.xs))
            }
            Text(text)
        }
    }
}

/** A real action that isn't the main one: outlined, marble text. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    val scale = animatedPressScale(source)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        border = BorderStroke(1.dp, if (enabled) Palette.Stone else Palette.Rope),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.xs),
        // 48dp: Android's minimum touch target, visible as well as tappable.
        modifier = modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.xs))
        }
        Text(text)
    }
}

/** Low-emphasis action: text only, bronze. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text) }
}

// ---------------------------------------------------------------- filters

/**
 * Every filter / single-choice chip in the app. Unselected: a Stone outline on the background,
 * Mist text. Selected: the bronze of the theme — a dim bronze fill, bronze edge and bronze text, plus
 * a check in front, so the choice is not told by colour alone ([showCheck] false for a chip whose
 * label already is the choice, like "Bară ▾"). Material gives it a 48dp touch area.
 */
@Composable
fun OdysseyFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    showCheck: Boolean = true,
    trailingIcon: ImageVector? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected && showCheck) {
            { Icon(AppIcons.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
        trailingIcon = trailingIcon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) } },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = Palette.Mist,
            iconColor = Palette.Mist,
            selectedContainerColor = Palette.BronzeShadow,
            selectedLabelColor = Palette.Bronze,
            selectedLeadingIconColor = Palette.Bronze,
            selectedTrailingIconColor = Palette.Bronze,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = Palette.Stone,
            selectedBorderColor = Palette.Bronze,
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp,
        ),
        modifier = modifier,
    )
}

/**
 * Widths of segments whose labels need [natural] px, sharing [total] px: each gets its label's
 * width plus an equal share of what is left, so every label has the same air on both sides
 * ("Mic dejun" no longer touches its edges while "Cină" floats in space). When even the labels
 * don't fit, each is scaled down in proportion (the label then shrinks its text). Sums to [total].
 */
internal fun segmentWidths(natural: List<Int>, total: Int): List<Int> {
    if (natural.isEmpty()) return emptyList()
    val sum = natural.sum()
    val widths = if (sum <= total) {
        val extra = (total - sum) / natural.size
        natural.map { it + extra }
    } else {
        natural.map { (it.toLong() * total / sum.coerceAtLeast(1)).toInt() }
    }
    // Rounding leftovers go to the last segment, so the row ends exactly on the outline.
    return widths.toMutableList().also { it[it.lastIndex] += total - widths.sum() }
}

/**
 * A single choice among a few short options, all on one line across the full width (unit, meal):
 * segments in a Stone outline, as wide as their label plus an equal share of the spare room
 * ([segmentWidths]); the chosen one in the chip's bronze (dim fill, bronze edge, bronze semibold
 * text). No check mark, so four labels fit a dialog; a label that still doesn't fit (large system
 * font) shrinks a step at a time instead of wrapping. 48dp tall; announced as radios. Not
 * [enabled] while a choice is being saved: taps are ignored and the labels dim.
 */
@Composable
fun OdysseySegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val outer = RoundedCornerShape(Radius.sm)
    val label = MaterialTheme.typography.labelLarge
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(outer)
            .border(1.dp, Palette.Stone, outer)
            .selectableGroup(),
        content = { SegmentItems(options, selectedIndex, onSelect, label, enabled) },
    ) { measurables, constraints ->
        val height = constraints.maxHeight
        val widths = segmentWidths(measurables.map { it.maxIntrinsicWidth(height) }, constraints.maxWidth)
        val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], height)) }
        layout(constraints.maxWidth, height) {
            var x = 0
            placeables.forEach { it.place(x, 0); x += it.width }
        }
    }
}

@Composable
private fun SegmentItems(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, label: TextStyle, enabled: Boolean) {
    options.forEachIndexed { index, option ->
        val selected = index == selectedIndex
        val shape = RoundedCornerShape(
            topStart = if (index == 0) Radius.sm else 0.dp,
            bottomStart = if (index == 0) Radius.sm else 0.dp,
            topEnd = if (index == options.lastIndex) Radius.sm else 0.dp,
            bottomEnd = if (index == options.lastIndex) Radius.sm else 0.dp,
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxHeight()
                // The hairline between segments, on each one's left edge (none before the first).
                .drawBehind {
                    if (index > 0) drawLine(Palette.Stone, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
                }
                .then(
                    if (selected) Modifier.background(Palette.BronzeShadow, shape).border(1.dp, Palette.Bronze, shape)
                    else Modifier,
                )
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(index) })
                // The least air a label gets; the spare width is shared out equally on top of it.
                .padding(horizontal = Space.xs),
        ) {
            BasicText(
                option,
                // One weight for every state: a bolder selected label would be wider and shift the
                // widths on each tap. The choice shows in the fill, the edge and the bronze.
                style = label.copy(
                    color = (if (selected) Palette.Bronze else Palette.Mist).copy(alpha = if (enabled) 1f else 0.5f),
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = label.fontSize, stepSize = 0.5.sp),
            )
        }
    }
}

// ---------------------------------------------------------------- states

/**
 * Nothing here yet. A faint helmet, what this place is for in a line, and — when there is one —
 * the action that fills it. ([text] alone keeps the short form used inside lists.)
 */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    art: ImageVector? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.xl),
    ) {
        val artSize = if (title != null) 88.dp else 56.dp
        if (art == null) {
            Image(remember { odysseyHelmetSilhouette(SolidColor(Palette.Rope)) }, contentDescription = null, modifier = Modifier.size(artSize))
        } else {
            Icon(art, contentDescription = null, tint = Palette.Stone, modifier = Modifier.size(artSize * 0.7f))
        }
        Spacer(Modifier.height(Space.md))
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(Space.xs))
        }
        Text(
            text,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Space.lg))
            PrimaryButton(actionLabel, onAction, modifier = Modifier)
        }
    }
}

/** Something failed: the Cyclops' eye, what happened in words, and what to do about it. */
@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth().padding(Space.xl),
    ) {
        CyclopsEye(Modifier.size(width = 72.dp, height = 64.dp))
        Spacer(Modifier.height(Space.md))
        Text(Strings.somethingWentWrong, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.xs))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(Space.md))
            SecondaryButton(Strings.retry, onRetry)
        }
    }
}

/**
 * A value running 0 → 1 over [durationMillis], again and again — for decorative loops (a swell, a
 * bob, a sweep). Under reduced motion it stays at 0, which every caller draws as its resting state.
 */
@Composable
fun rememberLoop(label: String, durationMillis: Int): Float {
    if (LocalReducedMotion.current) return 0f
    val value by rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis, easing = LinearEasing), RepeatMode.Restart),
        label = "$label-loop",
    )
    return value
}

/** A light passing over placeholders: content is on its way (a still placeholder under reduced motion). */
@Composable
fun Modifier.shimmer(): Modifier {
    if (LocalReducedMotion.current) return this.background(Palette.Plank)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1_200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer-x",
    )
    return this.background(
        Brush.linearGradient(
            colors = listOf(Palette.Plank, Palette.Rope, Palette.Plank),
            start = Offset(x * 600f - 300f, 0f),
            end = Offset(x * 600f, 0f),
        ),
    )
}

@Composable
fun SkeletonLine(width: Float = 1f, height: Dp = 14.dp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(width).height(height).clip(RoundedCornerShape(Radius.sm)).shimmer())
}

/**
 * Loading: the shape of what is coming (cards with lines), not a spinner. Works full screen and
 * as a list item.
 */
@Composable
fun Loading(modifier: Modifier = Modifier, cards: Int = 3, padding: Dp = Space.md) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        modifier = modifier.fillMaxWidth().padding(padding),
    ) {
        repeat(cards) { index ->
            Surface(
                shape = RoundedCornerShape(Radius.lg),
                color = Palette.Hull,
                border = BorderStroke(1.dp, Odyssey.hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    SkeletonLine(width = if (index % 2 == 0) 0.55f else 0.4f, height = 18.dp)
                    SkeletonLine(width = 0.9f)
                    SkeletonLine(width = 0.7f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- ornament

/**
 * A band of Greek key (meander), the border of ancient pottery: the one ornament, used to close a
 * hero or a title, never as decoration on every card.
 */
@Composable
fun MeanderBand(modifier: Modifier = Modifier, color: Color = Palette.Rope, height: Dp = 10.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val h = size.height
        val unit = h / 4f
        val step = unit * 5f
        val stroke = Stroke(width = unit * 0.7f, cap = StrokeCap.Square, join = StrokeJoin.Miter)
        // Whole motifs only, centred: the leftover is split between both ends (it all went to the right).
        val count = ((size.width + 0.5f) / step).toInt()
        var x = (size.width - count * step) / 2f
        val path = Path()
        // One motif per step: a square spiral that turns back on itself.
        repeat(count) {
            path.moveTo(x, h)
            path.lineTo(x, 0f)
            path.lineTo(x + unit * 4, 0f)
            path.lineTo(x + unit * 4, unit * 3)
            path.lineTo(x + unit * 1.5f, unit * 3)
            path.lineTo(x + unit * 1.5f, unit * 1.5f)
            path.lineTo(x + unit * 2.6f, unit * 1.5f)
            path.moveTo(x, h)
            path.lineTo(x + step, h)
            x += step
        }
        drawPath(path, color, style = stroke)
    }
}

/** The helmet and the name, as on the launcher: sign-in, onboarding. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, helmetSize: Dp = 96.dp) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(OdysseyHelmet, contentDescription = null, modifier = Modifier.size(helmetSize))
        Spacer(Modifier.height(Space.md))
        Text(
            Strings.appName.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 3),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The small helmet in the Workout header, tinted [color]: the classic front-view shape (see [classicHelmetSilhouette]). */
@Composable
fun HelmetMark(modifier: Modifier = Modifier, color: Color = Palette.Bronze) {
    Image(
        remember(color) { classicHelmetSilhouette(SolidColor(color)) },
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier,
    )
}
