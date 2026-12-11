package com.odyssey.fitnessapp.domain

/**
 * The voyage home: every finished workout moves you along Odysseus's route, from Troy to Ithaca,
 * through the episodes of the Odyssey. A long-term goal that rewards showing up (workouts done,
 * not weight lifted), computed on the phone from finished workouts — nothing stored.
 *
 * The gaps grow along the way, like the voyage: the first stages come within weeks, Ithaca after
 * about a year of training four times a week.
 */
enum class JourneyStage(val key: String, val workouts: Int) {
    TROY("troy", 1),
    CICONES("cicones", 5),
    LOTUS_EATERS("lotus", 10),
    CYCLOPS("cyclops", 20),
    AEOLUS("aeolus", 30),
    LAESTRYGONIANS("laestrygonians", 40),
    CIRCE("circe", 55),
    UNDERWORLD("underworld", 70),
    SIRENS("sirens", 90),
    SCYLLA("scylla", 110),
    HELIOS("helios", 135),
    CALYPSO("calypso", 165),
    PHAEACIANS("phaeacians", 200),
    ITHACA("ithaca", 250),
}

/** Where [workouts] finished workouts have taken you. */
data class Journey(val workouts: Int) {
    init {
        require(workouts >= 0) { "workouts must not be negative" }
    }

    /** The last stage reached; null before the first workout (still on the shore at Troy). */
    val current: JourneyStage? = JourneyStage.entries.lastOrNull { workouts >= it.workouts }

    /** The stage ahead; null once home. */
    val next: JourneyStage? = JourneyStage.entries.firstOrNull { workouts < it.workouts }

    val home: Boolean get() = next == null

    /** Workouts still needed for [next]. */
    val remaining: Int get() = next?.let { it.workouts - workouts } ?: 0

    /** Progress from [current] to [next], 0..1 (1 when home). */
    val progressToNext: Float
        get() {
            val to = next ?: return 1f
            val from = current?.workouts ?: 0
            return (workouts - from).toFloat() / (to.workouts - from)
        }

    /** Progress over the whole voyage, 0..1. */
    val overall: Float get() = (workouts.toFloat() / JourneyStage.ITHACA.workouts).coerceAtMost(1f)

    /** The stage reached exactly by the last workout, if it reached one: worth announcing. */
    val justReached: JourneyStage? get() = current?.takeIf { it.workouts == workouts }
}
