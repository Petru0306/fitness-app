package com.odyssey.fitnessapp.domain

/**
 * Every finished workout is a canto of your own Odyssey: the 24th is "Cântul XXIV". The number is
 * the count of finished workouts (the same count that moves the ship on the journey), written in
 * Roman numerals.
 */
object Canto {
    private val numerals = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC",
        50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
    )

    /** [n] in Roman numerals, 1..3999 (beyond that the plain number: nobody will notice the gap). */
    fun roman(n: Int): String {
        require(n >= 1) { "cantos start at 1" }
        if (n > 3999) return n.toString()
        var rest = n
        return buildString {
            for ((value, symbol) in numerals) {
                while (rest >= value) {
                    append(symbol)
                    rest -= value
                }
            }
        }
    }

    /** Which of [count] closing verses canto [n] gets: they rotate, so neighbours never repeat. */
    fun verseIndex(n: Int, count: Int): Int {
        require(count > 0)
        return (n - 1).mod(count)
    }
}

/** The part of the day, for the greeting's epithet ("rosy-fingered dawn" in the morning). */
enum class DayPart {
    DAWN, DAY, DUSK, NIGHT;

    companion object {
        fun of(hour: Int): DayPart = when (hour) {
            in 5..11 -> DAWN
            in 12..17 -> DAY
            in 18..21 -> DUSK
            else -> NIGHT
        }
    }
}
