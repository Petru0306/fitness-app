package com.odyssey.fitnessapp.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The design tokens. Every screen takes its colours, spacing, corner radii and motion from here
 * (through MaterialTheme and [Odyssey]), never from literals.
 *
 * Look: night at sea in a bronze age. Near-black with a cold blue cast (the film's teaser grading),
 * marble-white text, and one warm accent, bronze — the gold spine of a helmet — used sparingly:
 * the main action of a screen, progress, records. A quiet Aegean blue carries secondary information.
 */
object Palette {
    // Greys, dark to light: the sea at night up to marble. Backgrounds use the first five, text the last three.
    val Abyss = Color(0xFF0A0E14)
    val Deep = Color(0xFF0E131A)
    val Hull = Color(0xFF121820)
    val HullHigh = Color(0xFF161D26)
    val Plank = Color(0xFF1A222C)
    val Rope = Color(0xFF263140)
    val Stone = Color(0xFF3A4757)
    val Fog = Color(0xFF808B99) // ≥ 4.5:1 on every surface up to Plank (was 6E7987, 3.6:1 on cards)
    val Mist = Color(0xFFA3AEBB)
    val Marble = Color(0xFFE9EDF2)

    // Bronze: the only warm colour.
    val BronzeLight = Color(0xFFE3C478)
    val Bronze = Color(0xFFC9A24A)
    val BronzeDeep = Color(0xFF9A7428)
    val BronzeInk = Color(0xFF1C1405)
    val BronzeShadow = Color(0xFF2A2312)

    // Terracotta: the clay of a black-figure vase. Only for illustrations and ornament bands,
    // never for actions or meaning (bronze is still the one warm accent that asks for a tap).
    val Terracotta = Color(0xFFB5502F)
    val TerracottaDeep = Color(0xFF7A3520)

    // Hotter clay, only on the warrior's muscles.
    val TerracottaLight = Color(0xFFDE7346)
    val TerracottaPale = Color(0xFFF5AC7C)

    // Aegean: cold, secondary.
    val Aegean = Color(0xFF7FA3C4)
    val AegeanShadow = Color(0xFF17222E)
    val AegeanPale = Color(0xFFCFE0F0)

    // Meaning.
    val Laurel = Color(0xFF8DB07A)
    val LaurelShadow = Color(0xFF1A2416)
    val Ochre = Color(0xFFE09A4F)
    val OchreShadow = Color(0xFF33240F)
    val Blood = Color(0xFFE06A5C)
    val BloodShadow = Color(0xFF3A1A17)
}

/** Spacing scale (dp). Paddings, gaps and offsets use only these. */
object Space {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp

    /** Horizontal margin of screen content. */
    val screen = md

    /** Between sections of a screen. */
    val section = lg
}

/** Corner radii: inputs and chips 8, buttons pill, cards 16, sheets and hero cards 24. */
object Radius {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

/** True when the system asks for less motion: loops stop, illustrations rest (set by FitnessTheme). */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Motion: short, decelerating, never decorative for its own sake. */
object Motion {
    const val FAST = 150
    const val MEDIUM = 220
    const val SLOW = 300

    /** Emphasised deceleration: things arrive quickly and settle. */
    val Settle: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Things that leave the screen. */
    val Leave: Easing = CubicBezierEasing(0.3f, 0f, 1f, 1f)
}

/** Colours outside Material's scheme: meaning (success/warning) and the bronze gradient. */
object Odyssey {
    val success = Palette.Laurel
    val successContainer = Palette.LaurelShadow
    val warning = Palette.Ochre
    val warningContainer = Palette.OchreShadow

    /** Lit bronze, left to right: highlights, records, the journey's progress. */
    val bronzeGradient: Brush = Brush.linearGradient(listOf(Palette.BronzeLight, Palette.Bronze, Palette.BronzeDeep))

    /** Faint wash from the top of a hero card: depth without a border. */
    val heroWash: Brush = Brush.verticalGradient(listOf(Color(0xFF1E2A38), Palette.Plank))

    /** Hairline that separates surfaces on a dark background. */
    val hairline = Palette.Rope
}
