package com.odyssey.fitnessapp.ui

import com.odyssey.fitnessapp.ui.components.segmentWidths
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the segmented control shares its width: label + equal air, or a proportional squeeze. */
class SegmentWidthsTest {
    @Test
    fun theSpareWidthIsSharedEquallySoEveryLabelHasTheSameAir() {
        // "Mic dejun", "Prânz", "Cină", "Gustări" with 100 px of room left: 25 px more each.
        assertEquals(listOf(105, 75, 65, 85), segmentWidths(listOf(80, 50, 40, 60), 330))
    }

    @Test
    fun roundingLeftoversGoToTheLastSegmentSoTheRowEndsOnTheOutline() {
        val widths = segmentWidths(listOf(10, 10, 10), 101)
        assertEquals(listOf(33, 33, 35), widths)
        assertEquals(101, widths.sum())
    }

    @Test
    fun labelsWiderThanTheRowAreScaledDownInProportion() {
        val widths = segmentWidths(listOf(200, 100), 150)
        assertEquals(listOf(100, 50), widths)
        // 70 × 100 / 210 = 33.3 each, rounded down; the 1 px left over goes to the last one,
        // so the row is exactly as wide as the outline (100), not as wide as the labels wanted.
        assertEquals(listOf(33, 33, 34), segmentWidths(listOf(70, 70, 70), 100))
    }

    @Test
    fun noOptionsNoSegments() {
        assertEquals(emptyList(), segmentWidths(emptyList(), 300))
    }
}
