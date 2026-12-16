package com.odyssey.fitnessapp.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/*
 * The illustrations: flat silhouettes in the manner of Attic black-figure vases — clay, black and
 * a touch of bronze. Original drawings (not from the film or any vase), kept as path data so they
 * stay crisp at any size and need no image files. Each one is drawn in its own small view box and
 * scaled to fit the composable, centred.
 *
 * They are used with a purpose — an empty state, a stage, the end of a canto — never as filler.
 */

private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()

/** Draws [draw] in a [width]×[height] view box, scaled to fit and centred. */
private fun DrawScope.inViewBox(width: Float, height: Float, draw: DrawScope.() -> Unit) {
    val s = min(size.width / width, size.height / height)
    val dx = (size.width - width * s) / 2f
    val dy = (size.height - height * s) / 2f
    withTransform({
        translate(dx, dy)
        scale(s, s, pivot = Offset.Zero)
    }) { draw() }
}

private fun Modifier.described(description: String?) =
    if (description == null) this else semantics { contentDescription = description }

// ---------------------------------------------------------------- the ship

private val triremeHull by lazy { svg("M4 40 C20 52 76 52 92 36 L84 36 C70 42 26 42 12 38 Z") }
private val triremeSail by lazy { svg("M50 10 C64 14 66 28 50 34 Z") }
private val triremeOars by lazy { svg("M18 44 L12 56 M28 46 L24 58 M38 47 L36 59 M58 47 L60 59 M68 46 L72 58") }

/** Odysseus' ship: a clay hull, a bronze sail, oars in the water. View box 96×64. */
@Composable
fun Trireme(modifier: Modifier = Modifier, description: String? = null, oars: Boolean = true) {
    val hull = Palette.Terracotta
    val sail = Palette.Bronze
    val mast = Palette.Marble
    val water = Palette.Aegean
    Canvas(modifier.described(description)) {
        inViewBox(96f, 64f) {
            drawPath(triremeHull, hull)
            drawLine(mast, Offset(48f, 8f), Offset(48f, 38f), strokeWidth = 2f)
            drawPath(triremeSail, sail)
            if (oars) drawPath(triremeOars, water, style = Stroke(1.5f, cap = StrokeCap.Round))
        }
    }
}

// ---------------------------------------------------------------- the amphora

private val amphoraBody by lazy { svg("M24 4 H40 V10 C40 14 52 20 52 38 C52 56 40 68 32 72 C24 68 12 56 12 38 C12 20 24 14 24 10 Z") }

/**
 * An amphora filled to [fraction] (0–1, more shows as full with a [overColor] rim) with [liquid]
 * that settles in on first show and keeps a slow swell. View box 64×76.
 */
@Composable
fun Amphora(
    fraction: Float,
    liquid: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
    overColor: Color = Palette.Blood,
) {
    val level by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(Motion.SLOW * 3, easing = Motion.Settle), label = "amphora")
    val swell by rememberInfiniteTransition(label = "amphora-swell").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4_000, easing = LinearEasing), RepeatMode.Restart),
        label = "amphora-phase",
    )
    val clay = Palette.Terracotta
    val inside = Palette.Hull
    val over = fraction > 1f
    Canvas(modifier.described(description)) {
        inViewBox(64f, 76f) {
            drawPath(amphoraBody, inside)
            // The vessel holds liquid between y = 72 (empty) and y = 8 (brim).
            val surface = 72f - level * 64f
            clipPath(amphoraBody) {
                val wave = Path().apply {
                    moveTo(0f, surface)
                    var x = 0f
                    while (x <= 64f) {
                        lineTo(x, surface + sin((x / 64f + swell) * 2f * PI.toFloat()) * 1.8f)
                        x += 2f
                    }
                    lineTo(64f, 76f)
                    lineTo(0f, 76f)
                    close()
                }
                drawPath(wave, liquid)
            }
            drawPath(amphoraBody, if (over) overColor else clay, style = Stroke(2f, join = StrokeJoin.Round))
        }
    }
}

// ---------------------------------------------------------------- the laurel

private val laurelBranches by lazy { svg("M36 58 C14 52 8 30 16 10 M36 58 C58 52 64 30 56 10") }
private val laurelLeaves = listOf(
    Triple(14f, 22f, -30f), Triple(13f, 34f, -55f), Triple(20f, 46f, -75f),
    Triple(58f, 22f, 30f), Triple(59f, 34f, 55f), Triple(52f, 46f, 75f),
)

/** A laurel wreath, the mark of kleos (a record). View box 72×64. */
@Composable
fun LaurelWreath(modifier: Modifier = Modifier, color: Color = Palette.Bronze, description: String? = null) {
    Canvas(modifier.described(description)) {
        inViewBox(72f, 64f) {
            drawPath(laurelBranches, color, style = Stroke(3f, cap = StrokeCap.Round))
            laurelLeaves.forEach { (x, y, angle) ->
                rotate(angle, pivot = Offset(x, y)) {
                    drawOval(color, topLeft = Offset(x - 3.5f, y - 8f), size = androidx.compose.ui.geometry.Size(7f, 16f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the cyclops

private val eyeShape by lazy { svg("M4 32 C20 10 52 10 68 32 C52 54 20 54 4 32 Z") }
private val eyeLashes by lazy { svg("M10 14 L18 22 M62 14 L54 22 M36 4 V12") }

/** The Cyclops' single eye: for empty and lost places ("nobody here"). View box 72×64. */
@Composable
fun CyclopsEye(modifier: Modifier = Modifier, description: String? = null) {
    val clay = Palette.Terracotta
    val ink = Palette.Abyss
    val gold = Palette.BronzeLight
    val lash = Palette.Bronze
    Canvas(modifier.described(description)) {
        inViewBox(72f, 64f) {
            drawPath(eyeShape, clay)
            drawCircle(ink, 12f, Offset(36f, 32f))
            drawCircle(gold, 5f, Offset(36f, 32f))
            drawPath(eyeLashes, lash, style = Stroke(2f, cap = StrokeCap.Round))
        }
    }
}

// ---------------------------------------------------------------- the constellation

/**
 * The week streak as a constellation: up to [slots] stars on a fixed, irregular line; the last
 * [lit] are lit and joined (the newest a little larger), the next one waits as a dashed ring.
 */
@Composable
fun Constellation(lit: Int, modifier: Modifier = Modifier, slots: Int = 8, description: String? = null) {
    val star = Palette.BronzeLight
    val line = Palette.BronzeDeep
    val waiting = Palette.Fog
    // Heights of the stars, as fractions of the canvas: a constellation, not a chart.
    val heights = listOf(0.70f, 0.32f, 0.55f, 0.18f, 0.45f, 0.27f, 0.64f, 0.40f, 0.22f, 0.58f)
    Canvas(modifier.described(description)) {
        val count = slots.coerceIn(2, heights.size)
        val shown = lit.coerceIn(0, count - 1)
        val pad = 6.dp.toPx()
        val step = (size.width - 2 * pad) / (count - 1)
        fun at(i: Int) = Offset(pad + i * step, pad + heights[i] * (size.height - 2 * pad))
        for (i in 1 until shown) drawLine(line, at(i - 1), at(i), strokeWidth = 1.dp.toPx())
        for (i in 0 until shown) {
            val r = if (i == shown - 1) 3.5.dp.toPx() else 2.5.dp.toPx()
            drawCircle(star, r, at(i))
            if (i == shown - 1) drawCircle(star.copy(alpha = 0.25f), r * 2.4f, at(i))
        }
        drawCircle(
            waiting,
            3.dp.toPx(),
            at(shown),
            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))),
        )
    }
}

// ---------------------------------------------------------------- the canto scene

private val sceneSea by lazy { svg("M0 112 C40 104 70 120 110 112 S190 104 230 112 S310 120 350 110 V150 H0 Z") }
private val sceneIslands by lazy { svg("M20 112 C26 86 52 80 70 112 Z M250 110 C262 80 300 78 320 110 Z") }
private val sceneHull by lazy { svg("M110 106 C130 122 210 122 236 100 L224 100 C204 110 140 110 122 104 Z") }
private val sceneProw by lazy { svg("M232 100 C240 92 244 84 240 78") }
private val sceneSail by lazy { svg("M140 38 H204 L198 86 H146 Z") }
private val sceneSailSeams by lazy { svg("M150 46 H194 M152 58 H192 M154 70 H190") }
private val sceneOars by lazy { svg("M130 112 L120 132 M146 114 L138 136 M162 115 L158 138 M184 115 L186 138 M200 114 L206 136") }

/**
 * The picture on the canto card, painted as on a vase: black figures on clay — the moon, two
 * islands, the ship under sail on the waves. View box 350×150, background included.
 */
@Composable
fun CantoScene(modifier: Modifier = Modifier, description: String? = null) {
    val clay = Palette.Terracotta
    val black = Palette.Abyss
    val bob by rememberInfiniteTransition(label = "scene").animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(2_600, easing = Motion.Settle), RepeatMode.Reverse),
        label = "bob",
    )
    Canvas(modifier.described(description)) {
        drawRect(clay)
        inViewBox(350f, 150f) {
            drawCircle(black, 18f, Offset(290f, 36f))
            listOf(Offset(60f, 30f), Offset(96f, 18f), Offset(34f, 50f), Offset(200f, 20f)).forEach { drawCircle(black, 1.4f, it) }
            // Sea and islands sit a little low, so the hull rides above the waterline.
            withTransform({ translate(0f, 12f) }) { drawPath(sceneIslands, black) }
            withTransform({ translate(0f, bob) }) {
                drawPath(sceneHull, black)
                drawPath(sceneProw, black, style = Stroke(4f, cap = StrokeCap.Round))
                drawLine(black, Offset(172f, 30f), Offset(172f, 104f), strokeWidth = 3f)
                drawPath(sceneSail, black)
                drawPath(sceneSailSeams, clay, style = Stroke(1.5f))
                drawPath(sceneOars, black, style = Stroke(2.5f, cap = StrokeCap.Round))
            }
            withTransform({ translate(0f, 12f) }) { drawPath(sceneSea, black) }
        }
    }
}

// ---------------------------------------------------------------- bands

/**
 * The running wave (Vitruvian scroll): the band of nutrition and rest, as the meander is the band
 * of training. Same use as [MeanderBand]: to close a title or a hero, not on every card.
 */
@Composable
fun WaveBand(modifier: Modifier = Modifier, color: Color = Palette.Stone, height: Dp = 14.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val h = size.height
        val step = h * 2.2f
        val stroke = Stroke(width = h * 0.1f, cap = StrokeCap.Round)
        val path = Path()
        var x = 0f
        while (x + step <= size.width + 0.5f) {
            // A crest that curls back on itself, then runs on to the next.
            path.moveTo(x, h * 0.8f)
            path.cubicTo(x + step * 0.22f, h * 0.8f, x + step * 0.28f, h * 0.2f, x + step * 0.5f, h * 0.2f)
            path.cubicTo(x + step * 0.67f, h * 0.2f, x + step * 0.72f, h * 0.55f, x + step * 0.61f, h * 0.6f)
            path.cubicTo(x + step * 0.53f, h * 0.65f, x + step * 0.5f, h * 0.42f, x + step * 0.58f, h * 0.42f)
            path.moveTo(x + step * 0.5f, h * 0.2f)
            path.cubicTo(x + step * 0.72f, h * 0.2f, x + step * 0.78f, h * 0.8f, x + step, h * 0.8f)
            x += step
        }
        drawPath(path, color, style = stroke)
    }
}

/** Diamonds with a bronze dot: the band of progress (measurements, photos, the calendar). */
@Composable
fun DiamondBand(modifier: Modifier = Modifier, color: Color = Palette.TerracottaDeep, dot: Color = Palette.Bronze, height: Dp = 12.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val h = size.height
        val step = h * 1.5f
        val path = Path()
        var x = 0f
        while (x + step <= size.width + 0.5f) {
            path.moveTo(x, h / 2)
            path.lineTo(x + step / 2, 1f)
            path.lineTo(x + step, h / 2)
            path.lineTo(x + step / 2, h - 1f)
            path.close()
            drawCircle(dot, h * 0.12f, Offset(x + step / 2, h / 2))
            x += step
        }
        drawPath(path, color, style = Stroke(h * 0.1f, join = StrokeJoin.Miter))
    }
}

// ---------------------------------------------------------------- the clepsydra

private val clepsydraVessel by lazy {
    svg("M14 8 H78 C78 40 54 50 50 60 C54 70 78 80 78 112 H14 C14 80 38 70 42 60 C38 50 14 40 14 8 Z")
}

/**
 * The rest timer as a water clock. [fraction] is the rest still left (1 → 0): the upper bowl holds
 * it, the lower bowl what has run through, and while [running] a thin stream falls between them.
 * View box 92×120.
 */
@Composable
fun Clepsydra(fraction: Float, running: Boolean, modifier: Modifier = Modifier, description: String? = null) {
    val water = Palette.Aegean
    val glass = Palette.Deep
    val rim = Palette.Bronze
    val phase by rememberInfiniteTransition(label = "clepsydra").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing), RepeatMode.Restart),
        label = "clepsydra-phase",
    )
    val left = fraction.coerceIn(0f, 1f)
    Canvas(modifier.described(description)) {
        inViewBox(92f, 120f) {
            drawPath(clepsydraVessel, glass)
            clipPath(clepsydraVessel) {
                fun surface(top: Float, amp: Float) = Path().apply {
                    moveTo(0f, top)
                    var x = 0f
                    while (x <= 92f) {
                        lineTo(x, top + sin((x / 46f + phase) * PI.toFloat()) * amp)
                        x += 2f
                    }
                }
                // Upper bowl: water between y = 58 (empty) and y = 12 (full).
                val upper = 58f - left * 46f
                drawPath(surface(upper, 1.5f).apply { lineTo(92f, 60f); lineTo(0f, 60f); close() }, water.copy(alpha = 0.9f))
                // Lower bowl: fills from y = 112 up to y = 66.
                val lower = 112f - (1f - left) * 46f
                drawPath(surface(lower, 1.2f).apply { lineTo(92f, 120f); lineTo(0f, 120f); close() }, water.copy(alpha = 0.55f))
                if (running && left > 0f) drawRect(water.copy(alpha = 0.75f), Offset(45f, 58f), androidx.compose.ui.geometry.Size(2f, lower - 58f))
            }
            drawPath(clepsydraVessel, rim, style = Stroke(2f, join = StrokeJoin.Round))
            drawLine(rim, Offset(8f, 6f), Offset(84f, 6f), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(rim, Offset(8f, 114f), Offset(84f, 114f), strokeWidth = 4f, cap = StrokeCap.Round)
        }
    }
}
