package com.odyssey.fitnessapp.domain

import kotlin.math.abs
import kotlin.math.roundToInt

/** Something of the Odyssey's world with a (generous) weight. Its words are in Strings. */
enum class TaleObject(val kg: Int) {
    SHIELD(7), LYRE(3), WINE_CUP(1), CAULDRON(15), HOUND(30), ARMOUR(32), AMPHORA(45), LOOM(50), WIND_BAG(60),
    SIREN(70), RAM(90), ULYSSES(110), CIRCE_PIG(120), ANCHOR(150), SCYLLA_HEAD(180), LION(220), OLIVE_BED(300), MAST(400),
    WAR_HORSE(450), CERBERUS(500), OIL_JAR(600), SUN_OX(750), CHARIOT(1_000), CYCLOPS(1_500), THROWN_ROCK(2_500), TROY_GATE(3_000),
    CAVE_DOOR(5_000), TROJAN_HORSE(7_000), SUITORS(8_000), SHIP(10_000), TEMPLE_COLUMN(12_000),
}

/** What the repetitions of a bodyweight workout are compared with: one of each per repetition. */
enum class TaleAct {
    OAR_STROKES, OLYMPUS_STEPS, WEB_KNOTS, ARROWS, SHEEP, WAVES, SIREN_NOTES, BEACH_STEPS, WALL_STAIRS, STARS, PITCHED_STONES, HAMMER_BLOWS,
}

/** The small joke under the volume. [key] is what is remembered, so it doesn't come back too soon. */
sealed interface Tale {
    val key: String

    data class Volume(val thing: TaleObject, val count: Int) : Tale {
        override val key get() = thing.name
    }

    data class Reps(val act: TaleAct, val count: Int) : Tale {
        override val key get() = act.name
    }
}

object VolumeTale {
    /** How many past jokes are kept from coming back. */
    const val MEMORY = 10

    /** More of the same thing than this is a number, not a picture. */
    private const val MAX_COUNT = 40

    /** Rounding to whole things may be off by this much: "about two rams" has to be about two. */
    private const val TOLERANCE = 0.12

    /**
     * By weight lifted, or by [reps] when the workout was (almost) all bodyweight. [recent]: keys of
     * the latest jokes. The same [seed] (the workout) gives the same joke. Null without any sets.
     */
    fun pick(volumeKg: Long, reps: Int, recent: Collection<String>, seed: Int): Tale? {
        if (volumeKg >= MIN_VOLUME_KG) {
            val all = TaleObject.entries.mapNotNull { thing ->
                val ratio = volumeKg.toDouble() / thing.kg
                val count = ratio.roundToInt()
                if (count in 1..MAX_COUNT && abs(ratio - count) <= ratio * TOLERANCE) Tale.Volume(thing, count) else null
            }
            choose(all, recent, seed)?.let { return it }
            // Far past everything: only the heaviest still makes a picture.
            if (volumeKg > 0) return TaleObject.entries.last().let { Tale.Volume(it, (volumeKg.toDouble() / it.kg).roundToInt().coerceAtLeast(1)) }
        }
        if (reps <= 0) return null
        return choose(TaleAct.entries.map { Tale.Reps(it, reps) }, recent, seed)
    }

    private fun <T : Tale> choose(all: List<T>, recent: Collection<String>, seed: Int): T? {
        if (all.isEmpty()) return null
        val latest = recent.toList().takeLast(MEMORY)
        val fresh = all.filter { it.key !in latest }
        // Everything that fits was told lately: the one told longest ago.
        return if (fresh.isEmpty()) all.minBy { latest.lastIndexOf(it.key) } else fresh[seed.mod(fresh.size)]
    }

    private const val MIN_VOLUME_KG = 100
}
