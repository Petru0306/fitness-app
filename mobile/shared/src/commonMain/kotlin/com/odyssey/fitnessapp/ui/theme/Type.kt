package com.odyssey.fitnessapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.odyssey.fitnessapp.resources.Res
import com.odyssey.fitnessapp.resources.inter_bold
import com.odyssey.fitnessapp.resources.inter_medium
import com.odyssey.fitnessapp.resources.inter_regular
import com.odyssey.fitnessapp.resources.inter_semibold
import org.jetbrains.compose.resources.Font

/**
 * Outside the six sizes, on purpose and in one place: the canto's Roman numeral (the single
 * ceremonial number of the app), the day's calories inside the sun's arc (a gauge's centre needs
 * more than the 32 sp display to fill it) and the map's port names (the smallest text, still ≥ 11 sp).
 */
object OdysseyType {
    val numeralSize = 48.sp
    val numeralLine = 56.sp
    val numeralTracking = 0.04.em
    val gaugeNumberSize = 44.sp
    val gaugeNumberLine = 50.sp
    val chartLabelSize = 11.sp

    /** The calories under a calendar day: as small as the map's labels, never smaller. */
    val captionSize = 11.sp
    val captionLine = 14.sp
}

/** Digits of equal width, so numbers that change (timers, weights, totals) don't shift: `style.merge(TabularNumbers)`. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

/** Inter (SIL OFL 1.1,mobile/licenses/Inter-OFL.txt), bundled so Android and iOS look the same. */
@Composable
fun interFamily(): FontFamily = FontFamily(
    Font(Res.font.inter_regular, FontWeight.Normal),
    Font(Res.font.inter_medium, FontWeight.Medium),
    Font(Res.font.inter_semibold, FontWeight.SemiBold),
    Font(Res.font.inter_bold, FontWeight.Bold),
)

/**
 * Six sizes only — 32, 22, 17, 15, 13, 11 — with hierarchy from weight and colour:
 *   32 display: the one number that matters on a screen (timer, totals)
 *   22 title: screen titles
 *   17 heading: card titles
 *   15 body: text, buttons (semibold)
 *   13 label: secondary text
 *   11 overline: spaced capitals above sections, like the credits on a poster
 * Material's 15 slots map onto these, so its components follow along.
 */
@Composable
fun odysseyTypography(): Typography {
    val inter = interFamily()
    fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = inter,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = spacing.em,
    )
    val display = style(32, 38, FontWeight.SemiBold, -0.02)
    val title = style(22, 28, FontWeight.SemiBold, -0.01)
    val heading = style(17, 24, FontWeight.SemiBold)
    val body = style(15, 22, FontWeight.Normal)
    val label = style(13, 18, FontWeight.Medium)
    val overline = style(11, 16, FontWeight.SemiBold, 0.12)
    return Typography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = display,
        headlineLarge = title,
        headlineMedium = title,
        headlineSmall = title,
        titleLarge = title,
        titleMedium = heading,
        titleSmall = body.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = body,
        bodyMedium = body,
        bodySmall = label.copy(fontWeight = FontWeight.Normal),
        labelLarge = body.copy(fontWeight = FontWeight.SemiBold),
        labelMedium = label,
        labelSmall = overline,
    )
}
