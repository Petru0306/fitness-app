package com.odyssey.fitnessapp.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CantoTest {

    @Test
    fun romanNumerals() {
        val expected = mapOf(
            1 to "I", 3 to "III", 4 to "IV", 9 to "IX", 14 to "XIV", 24 to "XXIV", 40 to "XL",
            49 to "XLIX", 90 to "XC", 250 to "CCL", 444 to "CDXLIV", 1994 to "MCMXCIV", 3999 to "MMMCMXCIX",
        )
        expected.forEach { (n, roman) -> assertEquals(roman, Canto.roman(n), "canto $n") }
        assertEquals("4000", Canto.roman(4000))
        assertFailsWith<IllegalArgumentException> { Canto.roman(0) }
    }

    @Test
    fun versesRotateWithoutRepeatingNeighbours() {
        assertEquals(0, Canto.verseIndex(1, 10))
        assertEquals(9, Canto.verseIndex(10, 10))
        assertEquals(0, Canto.verseIndex(11, 10))
        for (n in 1..100) check(Canto.verseIndex(n, 10) != Canto.verseIndex(n + 1, 10))
    }

    @Test
    fun dayParts() {
        assertEquals(DayPart.NIGHT, DayPart.of(4))
        assertEquals(DayPart.DAWN, DayPart.of(5))
        assertEquals(DayPart.DAWN, DayPart.of(11))
        assertEquals(DayPart.DAY, DayPart.of(12))
        assertEquals(DayPart.DAY, DayPart.of(17))
        assertEquals(DayPart.DUSK, DayPart.of(18))
        assertEquals(DayPart.DUSK, DayPart.of(21))
        assertEquals(DayPart.NIGHT, DayPart.of(22))
        assertEquals(DayPart.NIGHT, DayPart.of(0))
    }
}
