package com.odyssey.fitnessapp.domain

/**
 * The user's display unit. Storage is always kg x 1000 ("milli"), exactly like the server
 * (kg with 3 decimals); values typed or shown in the user's unit have 2 decimals ("hundredths").
 * The rounding mirrors the backend's WeightUnit (HALF_UP), so a value round-trips identically
 * whether it was converted on the phone or on the server.
 */
enum class WeightUnit(val wire: String, val label: String, private val incrementHundredths: Long) {
    KG("kg", "kg", 250),
    LBS("lbs", "lbs", 500);

    /** Weight in this unit (2 decimals) -> stored kg x 1000. */
    fun toMilli(hundredths: Long): Long = when (this) {
        KG -> hundredths * 10
        // kg = lbs x 0.45359237 -> milli = hundredths x 4.5359237
        LBS -> roundHalfUp(hundredths * KG_PER_LB_E8, 10_000_000L)
    }

    /** Stored kg x 1000 -> weight in this unit, rounded to 2 decimals. */
    fun fromMilli(milli: Long): Long = when (this) {
        KG -> roundHalfUp(milli, 10)
        // lbs = kg / 0.45359237 -> hundredths = milli x 10^7 / KG_PER_LB_E8
        LBS -> roundHalfUp(milli * 10_000_000L, KG_PER_LB_E8)
    }

    /** One progression step (+2.5 kg / +5 lbs), in hundredths of this unit. */
    val progressionIncrement: Long get() = incrementHundredths

    /** "82.5 kg" */
    fun format(milli: Long, withUnit: Boolean = true): String =
        formatHundredths(fromMilli(milli)) + if (withUnit) " $label" else ""

    /**
     * A weight that was computed, not lifted (estimated 1RM, a record's estimate, a set's volume):
     * one decimal at most, "85.5 kg" / "20.3 kg" / "100 kg" — two would claim a precision the
     * estimate doesn't have. Every derived weight on screen goes through here, so they all agree.
     */
    fun formatDerived(milli: Long, withUnit: Boolean = true): String {
        val tenths = (fromMilli(milli) + 5) / 10
        val text = if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
        return text + if (withUnit) " $label" else ""
    }

    companion object {
        /** 0.45359237 x 10^8 */
        private const val KG_PER_LB_E8 = 45_359_237L

        fun fromWire(value: String?): WeightUnit = entries.firstOrNull { it.wire == value } ?: KG

        /** Non-negative values only (weights). */
        private fun roundHalfUp(numerator: Long, denominator: Long): Long = (numerator * 2 + denominator) / (denominator * 2)
    }
}

/** 8250 -> "82.5", 8000 -> "80", 8225 -> "82.25" */
fun formatHundredths(hundredths: Long): String {
    val whole = hundredths / 100
    val fraction = hundredths % 100
    return when {
        fraction == 0L -> whole.toString()
        fraction % 10 == 0L -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
}

/** A difference: 120 -> "+1.2", -50 -> "−0.5", 0 -> "0". */
fun formatSignedHundredths(hundredths: Long): String = when {
    hundredths > 0 -> "+" + formatHundredths(hundredths)
    hundredths < 0 -> "−" + formatHundredths(-hundredths)
    else -> "0"
}

/**
 * Parses a typed weight ("82.5", "82,5", "100") into hundredths of the unit. Null when it is not
 * a non-negative number with at most 2 decimals (the API's precision in the user's unit).
 */
fun parseHundredths(text: String): Long? {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty() || normalized.length > 9) return null
    val parts = normalized.split('.')
    if (parts.size > 2) return null
    val whole = parts[0].ifEmpty { "0" }
    val fraction = parts.getOrElse(1) { "" }
    if (!whole.all(Char::isDigit) || !fraction.all(Char::isDigit) || fraction.length > 2) return null
    if (parts.size == 2 && parts[0].isEmpty() && fraction.isEmpty()) return null
    return whole.toLong() * 100 + fraction.padEnd(2, '0').toLong()
}
