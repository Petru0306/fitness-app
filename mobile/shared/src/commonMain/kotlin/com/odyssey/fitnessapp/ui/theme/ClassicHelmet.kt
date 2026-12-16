package com.odyssey.fitnessapp.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The first logo's Corinthian helmet (front view: crest, nose guard, cheek pieces) as one silhouette.
 *
 * Copied from `odysseyHelmetSilhouette` in `OdysseyLogo.kt` as generated at commit a54ea24, before the
 * new logo (533154e). Kept by hand here, outside the generated file, because at the small size of the
 * Workout header the new helmet, seen from behind, reads like a chess pawn; this shape stays legible.
 * Only the Workout header uses it — everything else uses the generated logo.
 */
fun classicHelmetSilhouette(tint: Brush = SolidColor(Palette.Bronze)): ImageVector =
    ImageVector.Builder("ClassicHelmetSilhouette", 100.dp, 100.dp, 100f, 100f).apply {
        addPath(
            pathData = addPathNodes("M21,40 C19,15 35,1 50,1 C65,1 81,15 79,40 C76,26 64,17.5 50,17.5 C36,17.5 24,26 21,40 Z"),
            fill = tint,
        )
        addPath(pathData = addPathNodes("M46,16 L54,16 L53.5,21.5 L46.5,21.5 Z"), fill = tint)
        addPath(
            pathData = addPathNodes(
                "M50,20 C36,20 26,30 25,44 C24.5,54 26,62 24,70 C23,73 22,77 24,79 C30,80 38,84 43,91 " +
                    "C44,82 45,70 45.5,64 C42,60 34,58 30,52 C34,49 41,48 46.5,50 L47,60 Q50,63.5 53,60 " +
                    "L53.5,50 C59,48 66,49 70,52 C66,58 58,60 54.5,64 C55,70 56,82 57,91 C62,84 70,80 76,79 " +
                    "C78,77 77,73 76,70 C74,62 75.5,54 75,44 C74,30 64,20 50,20 Z",
            ),
            fill = tint,
        )
    }.build()
