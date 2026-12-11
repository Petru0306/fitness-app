package com.odyssey.fitnessapp.ui.components

import com.odyssey.fitnessapp.data.repository.LibraryExercise
import com.odyssey.fitnessapp.data.repository.MuscleGroupSection
import com.odyssey.fitnessapp.ui.Strings

/**
 * Exercise search that understands Romanian, although the library's names are English.
 *
 * Every word typed must match the exercise somewhere: its name, its muscle group or muscles, its
 * equipment (each both as the English key and the Romanian name), or — through [TERMS] — the
 * English word gym-goers' Romanian maps to ("genuflexiuni" → squat, "împins" → press). Diacritics
 * and case don't matter; small words ("la", "cu", "de") are ignored; a word still being typed
 * matches the start of a term ("genu" → genuflexiuni → squat).
 *
 * So "împins la piept cu gantere" finds Dumbbell Bench Press, "îndreptări românești" Romanian
 * Deadlift, "fesieri" every glute exercise, "bară" every barbell exercise.
 */
class ExerciseSearchIndex(private val sections: List<MuscleGroupSection>) {

    /** Everything an exercise can be found by, normalized, keyed by id. */
    private val haystacks: Map<String, String> = sections.flatMap { section ->
        section.exercises.map { exercise -> exercise.id to haystack(exercise, section.muscleGroupName) }
    }.toMap()

    fun filter(query: String): List<MuscleGroupSection> {
        // Per typed word, everything it may stand for; each word needs one of them in the exercise.
        val alternatives = words(query).map(::expand)
        if (alternatives.isEmpty()) return sections
        return sections.mapNotNull { section ->
            section.exercises
                .filter { e ->
                    val haystack = haystacks[e.id] ?: return@filter false
                    alternatives.all { options -> options.any { it in haystack } }
                }
                .takeIf { it.isNotEmpty() }
                ?.let { section.copy(exercises = it) }
        }
    }

    companion object {
        private val STOP_WORDS = setOf("la", "cu", "de", "pe", "din", "si", "in", "pt", "pentru", "a", "al", "ale", "cel", "the", "with")

        /**
         * Romanian stems (diacritics removed) → the English words they mean in exercise names.
         * A typed word matches a stem when it starts with it, or (3+ letters, still typing) when
         * the stem starts with the word.
         */
        val TERMS: List<Pair<String, List<String>>> = listOf(
            // Movements
            "genuflex" to listOf("squat"),
            "ghemuir" to listOf("squat"),
            "impins" to listOf("press", "push"),
            "imping" to listOf("press", "push"),
            "presa" to listOf("press"),
            "indrept" to listOf("deadlift"),
            "ramat" to listOf("row"),
            "vasl" to listOf("row"),
            "tractiun" to listOf("pull up", "pullup", "chin up", "chin", "pulldown"),
            "tractiuni" to listOf("pull up", "pullup", "chin up", "pulldown"),
            "flotar" to listOf("push up", "pushup"),
            "fluturar" to listOf("fly", "flye", "crossover"),
            "ridicar" to listOf("raise", "lift"),
            "flexi" to listOf("curl"),
            "extensi" to listOf("extension", "kickback", "pushdown"),
            "fandar" to listOf("lunge", "split squat"),
            "bulgar" to listOf("split squat", "bulgarian"),
            "romanes" to listOf("romanian"),
            "abdomen" to listOf("crunch", "sit up", "ab ", "abdominal"),
            "abdomin" to listOf("crunch", "sit up", "abdominal"),
            "scandur" to listOf("plank"),
            "pod" to listOf("bridge"),
            "paralel" to listOf("dip"),
            "rotati" to listOf("rotation", "twist", "russian"),
            "torsiun" to listOf("twist"),
            "saritur" to listOf("jump", "hop", "bound"),
            "intinder" to listOf("stretch"),
            "alergar" to listOf("run", "sprint"),
            "bicicl" to listOf("bike", "bicycle", "cycling"),
            "coard" to listOf("rope"),
            "franghi" to listOf("rope"),
            "mers" to listOf("walk", "carry"),
            "fermier" to listOf("farmer"),
            "varf" to listOf("calf raise", "toe"),
            "scuturar" to listOf("shrug"),
            // Position, angle, grip
            "inclinat" to listOf("incline"),
            "declinat" to listOf("decline"),
            "sezand" to listOf("seated"),
            "asezat" to listOf("seated"),
            "culcat" to listOf("lying"),
            "intins" to listOf("lying"),
            "lateral" to listOf("lateral", "side"),
            "frontal" to listOf("front"),
            "invers" to listOf("reverse"),
            "ingust" to listOf("close grip", "narrow"),
            "larg" to listOf("wide"),
            "unilateral" to listOf("one arm", "one leg", "single"),
            "priza" to listOf("grip"),
            // Body parts the names mention
            "piept" to listOf("chest", "bench", "pec"),
            "umer" to listOf("shoulder", "delt"),
            "spate" to listOf("back", "row"),
            "fesier" to listOf("glute", "hip thrust"),
            "sold" to listOf("hip"),
            "gamb" to listOf("calf", "calves"),
            "antebrat" to listOf("wrist", "forearm"),
            "incheiet" to listOf("wrist"),
            "dorsal" to listOf("lat"),
            "trapez" to listOf("shrug", "trap"),
            "gat" to listOf("neck"),
            "genunch" to listOf("knee"),
            "glezn" to listOf("ankle"),
            "brat" to listOf("arm"),
            // Equipment the names mention
            "bara" to listOf("barbell", "bar"),
            "gantera" to listOf("dumbbell"),
            "gantere" to listOf("dumbbell"),
            "cablu" to listOf("cable"),
            "scripete" to listOf("cable", "pulley"),
            "aparat" to listOf("machine", "lever"),
            "banda" to listOf("band"),
            "elastic" to listOf("band"),
            "minge" to listOf("ball"),
            "disc" to listOf("plate"),
        )

        fun normalize(text: String): String = text.lowercase()
            .replace('ă', 'a').replace('â', 'a').replace('î', 'i').replace('ș', 's').replace('ş', 's')
            .replace('ț', 't').replace('ţ', 't')
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")

        private fun words(query: String): List<String> =
            normalize(query).split(' ').filter { it.isNotEmpty() && it !in STOP_WORDS }

        private fun haystack(e: LibraryExercise, muscleGroup: String): String = buildList {
            add(e.name)
            add(muscleGroup)
            add(Strings.muscleGroup(muscleGroup))
            e.primaryMuscles.forEach {
                add(it.replace('_', ' '))
                add(Strings.muscle(it))
            }
            e.equipment?.let {
                add(it.replace('_', ' '))
                add(Strings.equipment(it))
            }
        }.joinToString(" ", prefix = " ", postfix = " ") { normalize(it) }

        /** The word itself plus the English words of every Romanian term it is (or is the start of). */
        fun expand(word: String): List<String> = listOf(word) + TERMS
            .filter { (stem, _) -> word.startsWith(stem) || (word.length >= 3 && stem.startsWith(word)) }
            .flatMap { (_, english) -> english.map(::normalize) }
    }
}
