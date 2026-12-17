package com.odyssey.fitnessapp.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.odyssey.fitnessapp.domain.Journey
import com.odyssey.fitnessapp.domain.JourneyStage
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.OdysseyType
import com.odyssey.fitnessapp.ui.theme.Palette
import kotlin.math.min

/*
 * The voyage as a sea chart: an imagined Aegean (no real coastline — the poem's geography is
 * legend anyway), the fourteen stages as ports on a winding route, the part sailed in bronze and
 * the ship where you are. Drawn in a 366×430 view box, scaled to fit.
 */

private const val MAP_W = 366f
private const val MAP_H = 430f

/** Where each stage lies on the chart, in [JourneyStage] order: Troy far east, Ithaca home in the middle. */
private val stagePoints = listOf(
    Offset(300f, 58f), // Troy
    Offset(328f, 128f), // Cicones
    Offset(300f, 196f), // Lotus-eaters
    Offset(222f, 168f), // Cyclops
    Offset(150f, 138f), // Aeolus
    Offset(72f, 112f), // Laestrygonians
    Offset(40f, 200f), // Circe
    Offset(48f, 290f), // Underworld
    Offset(110f, 346f), // Sirens
    Offset(180f, 384f), // Scylla
    Offset(254f, 340f), // Helios
    Offset(306f, 276f), // Calypso
    Offset(222f, 254f), // Phaeacians
    Offset(136f, 230f), // Ithaca
)

private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()

private val land by lazy {
    svg(
        "M250 0 H366 V92 C346 86 336 70 312 76 C290 52 266 30 250 0 Z" + // Troad
            "M0 236 C26 228 54 246 62 270 C54 300 26 312 0 312 Z" + // western shore
            "M96 380 C126 366 166 372 186 392 C172 414 116 414 96 380 Z" +
            "M178 108 C190 98 210 102 214 116 C202 126 186 124 178 108 Z" +
            "M14 76 C30 66 54 72 56 90 C40 98 20 94 14 76 Z" +
            "M276 214 C292 206 316 212 320 230 C304 240 286 236 276 214 Z" +
            "M110 230 C118 212 150 210 162 228 C152 248 122 250 110 230 Z", // Ithaca
    )
}

/** A Catmull-Rom curve through [points], sampled into a polyline: smooth, and easy to cut anywhere. */
private fun route(points: List<Offset>, samplesPerLeg: Int = 24): List<Offset> {
    val out = ArrayList<Offset>()
    for (i in 0 until points.lastIndex) {
        val p0 = points[(i - 1).coerceAtLeast(0)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[(i + 2).coerceAtMost(points.lastIndex)]
        for (k in 0 until samplesPerLeg) {
            val t = k / samplesPerLeg.toFloat()
            val t2 = t * t
            val t3 = t2 * t
            fun c(a: Float, b: Float, cc: Float, d: Float) =
                0.5f * (2 * b + (-a + cc) * t + (2 * a - 5 * b + 4 * cc - d) * t2 + (-a + 3 * b - 3 * cc + d) * t3)
            out += Offset(c(p0.x, p1.x, p2.x, p3.x), c(p0.y, p1.y, p2.y, p3.y))
        }
    }
    out += points.last()
    return out
}

private fun polyline(points: List<Offset>): Path = Path().apply {
    points.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
}

/** Position along the voyage in stage units: 0 = Troy, 13 = Ithaca (between stages: fractional). */
internal fun voyagePosition(journey: Journey): Float {
    val stages = JourneyStage.entries
    val current = journey.current ?: return 0f
    val index = stages.indexOf(current)
    return if (journey.home) index.toFloat() else index + journey.progressToNext
}

@Composable
fun AegeanMap(journey: Journey, modifier: Modifier = Modifier) {
    val stages = JourneyStage.entries
    val samplesPerLeg = 24
    val path = remember { route(stagePoints, samplesPerLeg) }
    val target = voyagePosition(journey)
    val sailed = remember { Animatable(0f) }
    LaunchedEffect(target) { sailed.animateTo(target, tween(Motion.SLOW * 5, easing = Motion.Settle)) }
    val measurer = rememberTextMeasurer()
    val reachedIndex = journey.current?.let { stages.indexOf(it) } ?: -1
    val nextIndex = journey.next?.let { stages.indexOf(it) }
    val description = journey.current?.let { Strings.stageName(it.key) } ?: Strings.journeyNotStarted

    val sea = Palette.Deep
    val swell = Palette.AegeanShadow
    val earth = Palette.Plank
    val shore = Palette.Rope
    val bronze = Palette.Bronze
    val dim = Palette.Stone
    val home = Palette.AegeanPale

    Canvas(modifier.semantics { contentDescription = description }) {
        val s = min(size.width / MAP_W, size.height / MAP_H)
        val dx = (size.width - MAP_W * s) / 2f
        val dy = (size.height - MAP_H * s) / 2f
        fun toScreen(o: Offset) = Offset(dx + o.x * s, dy + o.y * s)

        drawRect(sea)
        withTransform({
            translate(dx, dy)
            scale(s, s, pivot = Offset.Zero)
        }) {
            drawSwell(swell)
            drawPath(land, earth)
            drawPath(land, shore, style = Stroke(1f))

            val all = polyline(path)
            drawPath(all, dim, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))))
            val cut = (sailed.value * samplesPerLeg).toInt().coerceIn(0, path.lastIndex)
            if (cut > 0) drawPath(polyline(path.subList(0, cut + 1)), bronze, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))

            stagePoints.forEachIndexed { i, p ->
                when {
                    i == stages.lastIndex -> {
                        drawCircle(home, 8f, p, style = Stroke(2f))
                        drawCircle(home, 3f, p)
                    }
                    i <= reachedIndex -> drawCircle(bronze, 4f, p)
                    else -> drawCircle(dim, 4f, p, style = Stroke(1.5f))
                }
            }
            drawShip(path[cut])
        }

        // Names: start, where you are, where you're going, home — not all fourteen.
        val labelled = listOfNotNull(0, reachedIndex.takeIf { it > 0 }, nextIndex, stages.lastIndex).distinct()
        labelled.forEach { i ->
            val color = when (i) {
                stages.lastIndex -> home
                reachedIndex -> Palette.BronzeLight
                nextIndex -> Palette.Mist
                else -> Palette.Mist
            }
            val text = Strings.stageName(stages[i].key).uppercase()
            val layout = measurer.measure(
                text,
                TextStyle(fontSize = OdysseyType.chartLabelSize, fontWeight = FontWeight.SemiBold, letterSpacing = 0.12.em, color = color),
            )
            val at = toScreen(stagePoints[i])
            // Right of the port (clear of its ring), unless that would leave the chart.
            val gap = 12f * s + 4.dp.toPx()
            val x = if (at.x + gap + layout.size.width > size.width) at.x - gap - layout.size.width else at.x + gap
            drawText(layout, topLeft = Offset(x, at.y - layout.size.height / 2f))
        }
    }
}

private fun DrawScope.drawSwell(color: Color) {
    val path = Path()
    var y = 12f
    var row = 0
    while (y < MAP_H) {
        var x = if (row % 2 == 0) 0f else 20f
        while (x < MAP_W) {
            path.moveTo(x, y)
            path.quadraticTo(x + 5f, y - 4f, x + 10f, y)
            path.quadraticTo(x + 15f, y + 4f, x + 20f, y)
            x += 40f
        }
        y += 22f
        row++
    }
    drawPath(path, color, style = Stroke(1.2f))
}

private val shipHull by lazy { svg("M4 22 C12 28 34 28 42 18 L38 18 C30 22 14 22 8 20 Z") }
private val shipSail by lazy { svg("M23 3 C31 6 32 14 23 17 Z") }

/** The ship, in the chart's units, centred on [at]. */
private fun DrawScope.drawShip(at: Offset) {
    drawCircle(Palette.BronzeLight.copy(alpha = 0.18f), 18f, at)
    withTransform({ translate(at.x - 22f, at.y - 18f) }) {
        drawPath(shipHull, Palette.Terracotta)
        drawLine(Palette.Marble, Offset(22f, 2f), Offset(22f, 20f), strokeWidth = 1.5f)
        drawPath(shipSail, Palette.Bronze)
    }
}
