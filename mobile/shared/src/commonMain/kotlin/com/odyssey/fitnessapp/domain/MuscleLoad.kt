package com.odyssey.fitnessapp.domain

/**
 * How much each muscle worked, in half sets: a working set counts whole for the exercise's primary
 * muscles and half for the secondary ones. Keys are the library's muscles. Phone only.
 */
data class MuscleLoad(val halfSets: Map<String, Int>) {
    val isEmpty: Boolean get() = halfSets.isEmpty()

    /** Most worked first. */
    val ranked: List<Pair<String, Int>>
        get() = halfSets.toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    /** 0 (not worked) to [LEVELS]. */
    fun level(muscle: String, scale: Scale): Int {
        val half = halfSets[muscle] ?: return 0
        return scale.sets.count { half >= it * 2 }.coerceAtLeast(1)
    }

    /** Sets from which each level starts; less than the first still shows as the lightest. */
    enum class Scale(val sets: List<Int>) {
        /** One workout. */
        WORKOUT(listOf(1, 3, 5, 8)),

        /** A week: around 10 sets per muscle is the usual advice for growth. */
        WEEK(listOf(1, 5, 10, 15)),
    }

    companion object {
        const val LEVELS = 4
        val NONE = MuscleLoad(emptyMap())

        /** Custom exercises only know their group. */
        private val GROUP_MUSCLES = mapOf(
            "chest" to listOf("chest"),
            "back" to listOf("lats", "middle_back"),
            "shoulders" to listOf("shoulders"),
            "legs" to listOf("quadriceps", "hamstrings"),
            "biceps" to listOf("biceps"),
            "triceps" to listOf("triceps"),
            "core" to listOf("abdominals"),
            "glutes" to listOf("glutes"),
            "calves" to listOf("calves"),
            "forearms" to listOf("forearms"),
            "neck" to listOf("neck"),
        )

        /** [exercises]: how each is trained and its working sets. Stretching and cardio don't count as sets. */
        fun of(exercises: List<Pair<ExerciseProfile, Int>>): MuscleLoad {
            val load = mutableMapOf<String, Int>()
            exercises.forEach { (profile, sets) ->
                if (sets <= 0 || TrainingGuidance.kind(profile) in setOf(ExerciseKind.STRETCH, ExerciseKind.CARDIO)) return@forEach
                val primary = profile.primaryMuscles.ifEmpty { GROUP_MUSCLES[profile.muscleGroup].orEmpty() }.toSet()
                primary.forEach { load[it] = (load[it] ?: 0) + 2 * sets }
                (profile.secondaryMuscles.toSet() - primary).forEach { load[it] = (load[it] ?: 0) + sets }
            }
            return MuscleLoad(load)
        }
    }
}
