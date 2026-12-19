package com.odyssey.fitnessapp.domain

import kotlin.math.max

/**
 * What the app knows about how an exercise is trained, from the library content (or, for a custom
 * exercise, only its muscle group). Keys are the server's English identifiers.
 */
data class ExerciseProfile(
    val category: String? = null,
    val mechanic: String? = null,
    val equipment: String? = null,
    val primaryMuscles: List<String> = emptyList(),
    val muscleGroup: String? = null,
    val secondaryMuscles: List<String> = emptyList(),
    /** A static hold (plank): its "reps" are seconds. Stretches are held anyway. */
    val held: Boolean = false,
)

/** Training style of an exercise: drives the recommended sets/reps and the automatic rest. */
enum class ExerciseKind {
    /** Powerlifting, Olympic lifts, strongman: very heavy, few reps. */
    POWER,

    /** Multi-joint barbell lifts (squat, bench, deadlift, rows...). */
    HEAVY_COMPOUND,

    /** Other multi-joint lifts (dumbbells, cables, machines, bodyweight). */
    COMPOUND,

    /** Single-joint lifts (curls, raises, extensions...). */
    ISOLATION,

    /** Calves, forearms, neck: recover fast, respond to higher reps. */
    SMALL_MUSCLE,
    CORE,
    PLYOMETRIC,
    STRETCH,
    CARDIO,
}

/**
 * A sensible range for one exercise in a workout (general strength + muscle building). For
 * [holdSeconds] exercises (stretches) the "reps" are seconds held. [restSeconds]: typical rest
 * between working sets in the middle of the range.
 */
data class Recommendation(
    val setsMin: Int,
    val setsMax: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val holdSeconds: Boolean = false,
) {
    /** The routine default: the middle of the sets range. */
    val defaultSets: Int get() = (setsMin + setsMax) / 2

    fun setsInRange(sets: Int): Boolean = sets in setsMin..setsMax
}

/**
 * Rules of thumb used by coaches and the training literature, kept deliberately simple and
 * explainable: heavier, multi-joint, lower-body work needs longer rests (2-4 min) than isolation
 * or small-muscle work (1-1.5 min); a heavy set (≤ 5 reps) needs more than a light one (≥ 15);
 * a warm-up set needs little. Phone-only (the timer and the info page live here).
 */
object TrainingGuidance {
    private val LOWER_BODY = setOf("quadriceps", "hamstrings", "glutes", "lower_back")
    private val SMALL = setOf("calves", "forearms", "neck")
    private val BIG_GROUPS = setOf("chest", "back", "legs", "glutes")
    const val MIN_REST = 30
    const val MAX_REST = 300
    const val WARMUP_REST = 60
    private const val REPS_DROP = 3

    fun kind(profile: ExerciseProfile): ExerciseKind {
        val primary = profile.primaryMuscles
        return when {
            profile.category == "stretching" -> ExerciseKind.STRETCH
            profile.category == "cardio" -> ExerciseKind.CARDIO
            profile.category == "plyometrics" -> ExerciseKind.PLYOMETRIC
            profile.category in setOf("powerlifting", "olympic_weightlifting", "strongman") -> ExerciseKind.POWER
            primary.isNotEmpty() && primary.all { it == "abdominals" } -> ExerciseKind.CORE
            primary.isNotEmpty() && primary.all { it in SMALL } -> ExerciseKind.SMALL_MUSCLE
            profile.mechanic == "isolation" -> ExerciseKind.ISOLATION
            profile.mechanic == "compound" && profile.equipment == "barbell" -> ExerciseKind.HEAVY_COMPOUND
            profile.mechanic == "compound" -> ExerciseKind.COMPOUND
            // No library data (custom exercise): judge by its muscle group.
            profile.muscleGroup == "core" -> ExerciseKind.CORE
            profile.muscleGroup in SMALL -> ExerciseKind.SMALL_MUSCLE
            profile.muscleGroup in BIG_GROUPS -> ExerciseKind.COMPOUND
            else -> ExerciseKind.ISOLATION
        }
    }

    /** Null for cardio: sets × reps doesn't describe it. */
    fun recommendation(profile: ExerciseProfile): Recommendation? {
        val kind = kind(profile)
        val rest = restAfter(profile, reps = null, warmup = false)
        return when (kind) {
            ExerciseKind.POWER -> Recommendation(3, 5, 1, 5, rest)
            ExerciseKind.HEAVY_COMPOUND -> Recommendation(3, 5, 5, 8, rest)
            ExerciseKind.COMPOUND -> Recommendation(3, 4, 8, 12, rest)
            ExerciseKind.ISOLATION -> Recommendation(2, 4, 10, 15, rest)
            ExerciseKind.SMALL_MUSCLE -> Recommendation(3, 4, 12, 20, rest)
            ExerciseKind.CORE -> if (profile.held) Recommendation(2, 4, 30, 60, rest, holdSeconds = true)
            else Recommendation(2, 4, 12, 20, rest)
            ExerciseKind.PLYOMETRIC -> Recommendation(3, 5, 5, 8, rest)
            ExerciseKind.STRETCH -> Recommendation(2, 3, 20, 30, rest, holdSeconds = true)
            ExerciseKind.CARDIO -> null
        }
    }

    /**
     * Rest after a set, rounded to 15 s. [reps] = the set just done (null: a typical set of the
     * exercise, for the info page). Longer near failure ([rir] 0-1), for strength on multi-joint
     * lifts, and when the reps fell by [REPS_DROP] or more from the set before at the same weight
     * ([previousReps]): the rest before it was too short.
     */
    fun restAfter(
        profile: ExerciseProfile,
        reps: Int?,
        warmup: Boolean,
        rir: Int? = null,
        focus: TrainingFocus? = null,
        previousReps: Int? = null,
    ): Int {
        val kind = kind(profile)
        val base = when (kind) {
            ExerciseKind.POWER -> 180
            ExerciseKind.HEAVY_COMPOUND -> 150
            ExerciseKind.COMPOUND, ExerciseKind.PLYOMETRIC -> 120
            ExerciseKind.ISOLATION -> 90
            ExerciseKind.SMALL_MUSCLE, ExerciseKind.CORE, ExerciseKind.CARDIO -> 60
            ExerciseKind.STRETCH -> 30
        }
        if (warmup) return minOf(base, WARMUP_REST)

        val multiJoint = kind in setOf(ExerciseKind.POWER, ExerciseKind.HEAVY_COMPOUND, ExerciseKind.COMPOUND,
            ExerciseKind.PLYOMETRIC)
        var rest = base
        if (reps != null) {
            when {
                multiJoint && reps <= 3 -> rest = max(rest, 240)
                multiJoint && reps <= 5 -> rest = max(rest, 180)
                reps >= 15 -> rest -= 30
            }
        }
        val lowerBody = profile.primaryMuscles.any { it in LOWER_BODY } ||
            (profile.primaryMuscles.isEmpty() && profile.muscleGroup in setOf("legs", "glutes"))
        if (multiJoint && lowerBody) rest += 30
        if (rir != null && rir <= 1) rest += if (multiJoint) 30 else 15
        if (multiJoint && focus == TrainingFocus.STRENGTH) rest += 30
        if (reps != null && previousReps != null && previousReps - reps >= REPS_DROP) rest += 30
        return ((rest + 7) / 15 * 15).coerceIn(MIN_REST, MAX_REST)
    }
}
