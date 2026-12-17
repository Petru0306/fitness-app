package com.odyssey.fitnessapp.ui.nutrition.capture

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.LocalReducedMotion
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * The scan's visual language: a viewfinder with bronze corners, a light that sweeps over what is
 * being looked at, and points that light up as it passes. Used, at different sizes, on the "add
 * food" card, in the camera and while the meal is analysed, so the three read as one gesture.
 */

/** The four corner brackets of a viewfinder, breathing slightly while [breathing]. */
@Composable
fun ViewfinderCorners(
    modifier: Modifier = Modifier,
    color: Color = Palette.BronzeLight,
    stroke: Dp = 3.dp,
    length: Dp = 28.dp,
    radius: Dp = 16.dp,
    breathing: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "corners")
    // Breathing is decoration: still under reduced motion (the sweep and laser stay — they say "working").
    val breathes = breathing && !LocalReducedMotion.current
    val inset by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (breathes) 1f else 0f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "corners-inset",
    )
    Canvas(modifier) {
        val s = stroke.toPx()
        val d = inset * 4.dp.toPx() + s / 2
        drawCorners(Rect(d, d, size.width - d, size.height - d), color, s, length.toPx(), radius.toPx())
    }
}

internal fun DrawScope.drawCorners(rect: Rect, color: Color, stroke: Float, length: Float, radius: Float) {
    val r = min(radius, min(rect.width, rect.height) / 4)
    val l = min(length, min(rect.width, rect.height) / 2)
    val path = Path().apply {
        // Top left, top right, bottom right, bottom left: a line, the rounded corner, a line.
        moveTo(rect.left, rect.top + l); lineTo(rect.left, rect.top + r)
        quadraticTo(rect.left, rect.top, rect.left + r, rect.top); lineTo(rect.left + l, rect.top)
        moveTo(rect.right - l, rect.top); lineTo(rect.right - r, rect.top)
        quadraticTo(rect.right, rect.top, rect.right, rect.top + r); lineTo(rect.right, rect.top + l)
        moveTo(rect.right, rect.bottom - l); lineTo(rect.right, rect.bottom - r)
        quadraticTo(rect.right, rect.bottom, rect.right - r, rect.bottom); lineTo(rect.right - l, rect.bottom)
        moveTo(rect.left + l, rect.bottom); lineTo(rect.left + r, rect.bottom)
        quadraticTo(rect.left, rect.bottom, rect.left, rect.bottom - r); lineTo(rect.left, rect.bottom - l)
    }
    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
}

/**
 * A light sweeping down over the content, leaving a fading trail, with a lattice of points that
 * glow as it passes ([grid]). Something is being looked at.
 */
@Composable
fun Modifier.scanSweep(
    color: Color = Palette.BronzeLight,
    periodMs: Int = 2_200,
    grid: Boolean = true,
    gridStep: Dp = 22.dp,
): Modifier {
    val transition = rememberInfiniteTransition(label = "sweep")
    val progress by transition.animateFloat(
        initialValue = -0.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "sweep-y",
    )
    return drawWithContent {
        drawContent()
        val y = progress * size.height
        val trail = size.height * 0.35f
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.22f)), startY = y - trail, endY = y),
            topLeft = Offset(0f, y - trail),
            size = Size(size.width, trail),
        )
        if (grid) {
            val step = gridStep.toPx()
            val reach = step * 3
            val dot = 1.6.dp.toPx()
            var gy = step / 2
            while (gy < size.height) {
                val glow = max(0f, 1f - abs(gy - y) / reach)
                if (glow > 0f) {
                    var gx = step / 2
                    while (gx < size.width) {
                        drawCircle(color.copy(alpha = 0.75f * glow), radius = dot * (1f + glow), center = Offset(gx, gy))
                        gx += step
                    }
                }
                gy += step
            }
        }
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, color, color, Color.Transparent)),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

/**
 * Points that appear one after another on the picture and pulse: what the model is picking out.
 * Positions are fixed (fractions of the size), so nothing pretends to be a real detection.
 */
@Composable
fun DetectionPins(modifier: Modifier = Modifier, color: Color = Palette.BronzeLight) {
    val pins = remember { listOf(0.28f to 0.34f, 0.66f to 0.28f, 0.52f to 0.58f, 0.24f to 0.7f, 0.76f to 0.68f) }
    val transition = rememberInfiniteTransition(label = "pins")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = pins.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(pins.size * 900, easing = LinearEasing), RepeatMode.Restart),
        label = "pins-t",
    )
    Canvas(modifier) {
        pins.forEachIndexed { i, (fx, fy) ->
            // Each pin lives for two slots: grows, holds, fades.
            val phase = ((t - i + pins.size) % pins.size) / 2f
            if (phase > 1f) return@forEachIndexed
            val appear = min(1f, phase * 4f)
            val fade = if (phase > 0.75f) (1f - phase) * 4f else 1f
            val center = Offset(size.width * fx, size.height * fy)
            val r = 5.dp.toPx() * appear
            drawCircle(color.copy(alpha = 0.18f * fade), radius = r * 3.2f, center = center)
            drawCircle(color.copy(alpha = 0.9f * fade), radius = r, center = center)
            drawCircle(Palette.Abyss.copy(alpha = 0.6f * fade), radius = r * 0.45f, center = center)
        }
    }
}

/**
 * The barcode window: everything around it darkened, bronze corners, and a laser line moving
 * across it.
 */
@Composable
fun BarcodeWindow(modifier: Modifier = Modifier, widthFraction: Float = 0.8f, aspect: Float = 1.7f) {
    val transition = rememberInfiniteTransition(label = "laser")
    val laser by transition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(tween(1_300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "laser-y",
    )
    Canvas(modifier) {
        val w = size.width * widthFraction
        val h = w / aspect
        val rect = Rect(Offset((size.width - w) / 2, (size.height - h) / 2 - size.height * 0.06f), Size(w, h))
        val radius = 18.dp.toPx()
        val scrim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRoundRect(RoundRect(rect, CornerRadius(radius)))
        }
        drawPath(scrim, Palette.Abyss.copy(alpha = 0.62f))
        drawCorners(rect, Palette.BronzeLight, 3.dp.toPx(), 30.dp.toPx(), radius)
        val y = rect.top + rect.height * laser
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Palette.Bronze.copy(alpha = 0.25f), Color.Transparent), startY = y - 14.dp.toPx(), endY = y + 14.dp.toPx()),
            topLeft = Offset(rect.left + 12.dp.toPx(), y - 14.dp.toPx()),
            size = Size(rect.width - 24.dp.toPx(), 28.dp.toPx()),
        )
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, Palette.BronzeLight, Color.Transparent), startX = rect.left, endX = rect.right),
            start = Offset(rect.left + 12.dp.toPx(), y),
            end = Offset(rect.right - 12.dp.toPx(), y),
            strokeWidth = 2.dp.toPx(),
        )
    }
}

/**
 * What the analysis is doing, one step at a time: done steps get a laurel check, the current one
 * a turning arc. Steps advance on a timer; the last one waits for the answer.
 */
@Composable
fun AnalyzingSteps(steps: List<String>, modifier: Modifier = Modifier, stepMs: Long = 2_400) {
    var current by remember { mutableIntStateOf(0) }
    LaunchedEffect(steps) {
        while (current < steps.lastIndex) {
            delay(stepMs)
            current++
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        steps.forEachIndexed { i, text ->
            val state = when {
                i < current -> StepState.DONE
                i == current -> StepState.ACTIVE
                else -> StepState.PENDING
            }
            val textColor by animateColorAsState(
                when (state) {
                    StepState.DONE -> Palette.Mist
                    StepState.ACTIVE -> Palette.Marble
                    StepState.PENDING -> Palette.Fog
                },
                tween(Motion.MEDIUM),
                label = "step-text",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepIndicator(state)
                Spacer(Modifier.width(Space.sm))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = textColor)
            }
        }
    }
}

private enum class StepState { DONE, ACTIVE, PENDING }

@Composable
private fun StepIndicator(state: StepState) {
    val size = 22.dp
    when (state) {
        StepState.DONE -> Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(size).clip(CircleShape).background(Odyssey.successContainer),
        ) {
            Icon(AppIcons.Check, contentDescription = null, tint = Odyssey.success, modifier = Modifier.size(14.dp))
        }
        StepState.ACTIVE -> {
            val transition = rememberInfiniteTransition(label = "step-spin")
            val angle by transition.animateFloat(
                0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "step-angle",
            )
            Canvas(Modifier.size(size)) {
                val s = 2.5.dp.toPx()
                drawCircle(Palette.Rope, radius = this.size.minDimension / 2 - s / 2, style = Stroke(s))
                drawArc(
                    Palette.Bronze, startAngle = angle, sweepAngle = 100f, useCenter = false,
                    topLeft = Offset(s / 2, s / 2), size = Size(this.size.width - s, this.size.height - s),
                    style = Stroke(s, cap = StrokeCap.Round),
                )
            }
        }
        StepState.PENDING -> Box(Modifier.size(size).border(1.5.dp, Palette.Stone, CircleShape))
    }
}

/** A ring filled to [fraction] (animated from empty), with a value inside and a label under it. */
@Composable
fun MacroRing(
    fraction: Float,
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 64.dp,
) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(900, easing = Motion.Settle), label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(diameter)) {
            Canvas(Modifier.size(diameter)) {
                val s = 5.dp.toPx()
                val topLeft = Offset(s / 2, s / 2)
                val arcSize = Size(size.width - s, size.height - s)
                drawArc(Palette.Rope, 0f, 360f, false, topLeft, arcSize, style = Stroke(s))
                if (animated > 0f) {
                    drawArc(color, -90f, 360f * animated, false, topLeft, arcSize, style = Stroke(s, cap = StrokeCap.Round))
                }
            }
            Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.size(Space.xxs))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A whole number that counts up (or down) to [value] when it appears or changes. */
@Composable
fun CountingNumber(value: Int, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(value, tween(900, easing = Motion.Settle), label = "count")
    Text(shown.toString(), style = style, color = color, modifier = modifier)
}

/** A bronze circle that closes and a check drawn into it: saved. */
@Composable
fun SuccessMark(modifier: Modifier = Modifier, diameter: Dp = 96.dp) {
    val circle = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        circle.animateTo(1f, tween(Motion.SLOW * 2, easing = Motion.Settle))
        check.animateTo(1f, tween(Motion.SLOW, easing = Motion.Settle))
    }
    Canvas(modifier.size(diameter)) {
        val s = 4.dp.toPx()
        drawCircle(Palette.BronzeShadow, radius = size.minDimension / 2 * circle.value)
        drawArc(
            Palette.Bronze, -90f, 360f * circle.value, false,
            Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round),
        )
        if (check.value > 0f) {
            val path = Path().apply {
                moveTo(size.width * 0.3f, size.height * 0.52f)
                lineTo(size.width * 0.44f, size.height * 0.66f)
                lineTo(size.width * 0.71f, size.height * 0.38f)
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val partial = Path()
            measure.getSegment(0f, measure.length * check.value, partial, true)
            drawPath(partial, Palette.BronzeLight, style = Stroke(s * 1.4f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

/** The camera's shutter: a marble ring around a bronze disc that sinks when pressed. */
@Composable
fun ShutterButton(onClick: () -> Unit, contentDescription: String, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, tween(Motion.FAST, easing = Motion.Settle), label = "shutter")
    Box(
        modifier = modifier
            .size(76.dp)
            .border(4.dp, if (enabled) Palette.Marble else Palette.Stone, CircleShape)
            .padding(7.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (enabled) Odyssey.bronzeGradient else Brush.linearGradient(listOf(Palette.Rope, Palette.Rope)))
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
    )
}

/** Choice between the camera's modes, as on a phone camera: the chosen one in a bronze-tinted pill. */
@Composable
fun <T> ModeSwitcher(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.xxs),
        modifier = modifier.clip(RoundedCornerShape(50)).background(Palette.Abyss.copy(alpha = 0.55f)).padding(Space.xxs),
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            val background by animateColorAsState(if (chosen) Palette.BronzeShadow else Color.Transparent, tween(Motion.MEDIUM), label = "mode-bg")
            val text by animateColorAsState(if (chosen) Palette.BronzeLight else Palette.Mist, tween(Motion.MEDIUM), label = "mode-text")
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = text,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(background)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(horizontal = Space.md, vertical = Space.xs),
            )
        }
    }
}

