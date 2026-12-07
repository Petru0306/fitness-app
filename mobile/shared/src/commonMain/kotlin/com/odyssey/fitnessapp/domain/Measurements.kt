package com.odyssey.fitnessapp.domain

/**
 * Body measurements are fixed-point "e4" longs (4 decimals, the server's precision): cm for
 * lengths, % for body fat. Lengths are shown in cm or inches, following the weight unit
 * (kg -> cm, lbs -> in); a value typed with 2 decimals in either unit is stored exactly
 * (1 in = 2.54 cm, so in x100 x 254 = cm x 10^4) and comes back exactly.
 */
enum class MeasurementUnit(val wire: String, val minE4: Long, val maxE4: Long) {
    LENGTH("length", 1_0000L, 500_0000L),
    PERCENT("percent", 1_0000L, 75_0000L);

    fun accepts(valueE4: Long): Boolean = valueE4 in minE4..maxE4

    companion object {
        fun fromWire(value: String?): MeasurementUnit = entries.firstOrNull { it.wire == value } ?: LENGTH
    }
}

/** How a measurement is typed and shown. */
enum class MeasurementDisplay(val label: String) {
    CM("cm"),
    INCH("in"),
    PERCENT("%");

    /** Typed value in hundredths of this display unit -> stored e4. */
    fun toE4(hundredths: Long): Long = when (this) {
        CM, PERCENT -> hundredths * 100
        INCH -> hundredths * 254
    }

    /** Stored e4 -> hundredths of this display unit, HALF_UP. */
    fun fromE4(valueE4: Long): Long = when (this) {
        CM, PERCENT -> roundHalfUp(valueE4, 100)
        INCH -> roundHalfUp(valueE4, 254)
    }

    /** "84.5 cm", "33.27 in", "18.5 %" */
    fun format(valueE4: Long, withUnit: Boolean = true): String =
        formatHundredths(fromE4(valueE4)) + if (withUnit) " $label" else ""

    /** A difference between two values ("+1.2", "−0.5", "0"), in this unit. */
    fun formatChange(deltaE4: Long): String {
        val hundredths = if (deltaE4 < 0) -fromE4(-deltaE4) else fromE4(deltaE4)
        return when {
            hundredths > 0 -> "+" + formatHundredths(hundredths)
            hundredths < 0 -> "−" + formatHundredths(-hundredths)
            else -> "0"
        }
    }

    companion object {
        fun of(unit: MeasurementUnit, weightUnit: WeightUnit): MeasurementDisplay = when (unit) {
            MeasurementUnit.PERCENT -> PERCENT
            MeasurementUnit.LENGTH -> if (weightUnit == WeightUnit.LBS) INCH else CM
        }

        private fun roundHalfUp(numerator: Long, denominator: Long): Long = (numerator * 2 + denominator) / (denominator * 2)
    }
}

object MeasurementRules {
    /** Same limit as the server (V15 / MeasurementType.NAME_MAX). */
    const val MAX_TYPE_NAME_LENGTH = 100
}

enum class Pose(val wire: String) {
    FRONT("front"),
    SIDE("side"),
    BACK("back"),
    OTHER("other");

    companion object {
        fun fromWire(value: String?): Pose = entries.firstOrNull { it.wire == value } ?: OTHER
    }
}
