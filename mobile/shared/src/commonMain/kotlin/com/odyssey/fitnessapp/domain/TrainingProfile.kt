package com.odyssey.fitnessapp.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.yearsUntil

// The onboarding answers about training. Enum names are the API's. What the body should do (lose,
// gain...) is a separate question, asked by the targets questionnaire (GoalQuestionnaire.kt):
// someone can train for strength while losing weight.

enum class TrainingFocus { STRENGTH, HYPERTROPHY, GENERAL, HYBRID }

enum class Experience { BEGINNER, INTERMEDIATE, ADVANCED }

/** Where they train: only a shortcut that fills in [TrainingProfile.equipment]. */
enum class GymType { COMMERCIAL, HOME, CROSSFIT, BODYWEIGHT }

/** Null / empty = not answered. [equipment] and [priorityMuscles]: the exercise library's keys. */
data class TrainingProfile(
    val focus: TrainingFocus? = null,
    val experience: Experience? = null,
    val daysPerWeek: Int? = null,
    val sessionMinutes: Int? = null,
    val gymType: GymType? = null,
    val equipment: Set<String> = emptySet(),
    val priorityMuscles: Set<String> = emptySet(),
    /** True: the app recommends a plan; false: the user builds their own. */
    val guided: Boolean? = null,
    val sex: Sex? = null,
    val birthDate: LocalDate? = null,
    val heightCm: Double? = null,
)

enum class SetupStep { FOCUS, EXPERIENCE, SCHEDULE, EQUIPMENT, GUIDANCE }

object TrainingProfileRules {
    val DAYS = 1..7
    val MINUTE_CHOICES = listOf(30, 45, 60, 75, 90, 120)
    const val BODY_ONLY = "body_only"

    /** Not a library key (there a pull-up is "body_only"), but without one there are no pull-ups. */
    const val PULL_UP_BAR = "pull_up_bar"

    /** More than this and "priority" stops meaning anything. */
    const val MAX_PRIORITY_MUSCLES = 3

    /** What such a place usually has; the user corrects it. "other" is never asked about. */
    fun usualEquipment(gym: GymType): Set<String> = when (gym) {
        GymType.COMMERCIAL -> setOf("barbell", "dumbbell", "cable", "machine", BODY_ONLY, "kettlebells", "bands",
            "ez_curl_bar", "medicine_ball", "exercise_ball", "foam_roll", PULL_UP_BAR)
        GymType.HOME -> setOf("dumbbell", "bands", BODY_ONLY)
        GymType.CROSSFIT -> setOf("barbell", "dumbbell", "kettlebells", "medicine_ball", "bands", BODY_ONLY, PULL_UP_BAR)
        GymType.BODYWEIGHT -> setOf(BODY_ONLY)
    }

    /** Choosing a place replaces the equipment list. */
    fun withGym(profile: TrainingProfile, gym: GymType) = profile.copy(gymType = gym, equipment = usualEquipment(gym))

    /** One's own weight is always there, so it can't be taken out. */
    fun toggleEquipment(profile: TrainingProfile, key: String): TrainingProfile {
        val next = if (key in profile.equipment) profile.equipment - key else profile.equipment + key
        return profile.copy(equipment = next + BODY_ONLY)
    }

    /** Toggles a priority muscle; a new one past the limit is ignored. */
    fun togglePriority(profile: TrainingProfile, key: String): TrainingProfile = when {
        key in profile.priorityMuscles -> profile.copy(priorityMuscles = profile.priorityMuscles - key)
        profile.priorityMuscles.size >= MAX_PRIORITY_MUSCLES -> profile
        else -> profile.copy(priorityMuscles = profile.priorityMuscles + key)
    }

    fun canContinue(step: SetupStep, p: TrainingProfile): Boolean = when (step) {
        SetupStep.FOCUS -> p.focus != null
        SetupStep.EXPERIENCE -> p.experience != null
        SetupStep.SCHEDULE -> p.daysPerWeek in DAYS && p.sessionMinutes != null
        SetupStep.EQUIPMENT -> p.gymType != null && p.equipment.isNotEmpty()
        SetupStep.GUIDANCE -> p.guided != null
    }

    fun complete(p: TrainingProfile): Boolean = SetupStep.entries.all { canContinue(it, p) }

    fun ageOn(birthDate: LocalDate, today: LocalDate): Int = birthDate.yearsUntil(today)

    /** The birth date typed as 8 digits, day first ("12041995"); null if incomplete, impossible or out of range. */
    fun parseBirthDate(digits: String, today: LocalDate): LocalDate? {
        if (digits.length != 8 || !digits.all { it in '0'..'9' }) return null
        val date = try {
            LocalDate(digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt())
        } catch (e: IllegalArgumentException) {
            return null
        }
        return date.takeIf { it <= today && ageOn(it, today) in GoalQuestionnaireRules.AGE }
    }

    fun birthDateDigits(date: LocalDate): String =
        date.day.toString().padStart(2, '0') + (date.month.ordinal + 1).toString().padStart(2, '0') +
            date.year.toString().padStart(4, '0')
}

/** Reps in reserve: how many more reps the user felt they could do. [MAX] means "that many or more". */
object Rir {
    const val MAX = 6
    val VALUES = 0..MAX

    fun label(rir: Int): String = if (rir >= MAX) "$MAX+" else rir.toString()
}

/** A part of the body the user wants to spare. Stays on the phone: it is health data. */
enum class BodyArea { NECK, SHOULDER, ELBOW, WRIST, LOWER_BACK, HIP, KNEE, ANKLE }

/**
 * Which areas an exercise loads noticeably, judged from the muscles it works. The library has no
 * joint data, so this is a rule of thumb for a warning ("go easy"), never a medical statement: it
 * errs toward naming too many, and says nothing about exercises without muscle data.
 */
object AreaLoad {
    private val LEGS = setOf("quadriceps", "hamstrings", "glutes", "calves")

    fun of(primary: Collection<String>, secondary: Collection<String>, category: String?): Set<BodyArea> {
        if (category == "stretching") return emptySet()
        val jumps = category == "plyometrics" && primary.any { it in LEGS }
        return buildSet {
            if (primary.any { it == "neck" || it == "traps" }) add(BodyArea.NECK)
            if ("shoulders" in primary || "shoulders" in secondary || "chest" in primary) add(BodyArea.SHOULDER)
            if (primary.any { it == "biceps" || it == "triceps" || it == "forearms" }) add(BodyArea.ELBOW)
            if ("forearms" in primary || "forearms" in secondary) add(BodyArea.WRIST)
            if ("lower_back" in primary || "lower_back" in secondary) add(BodyArea.LOWER_BACK)
            if (primary.any { it == "glutes" || it == "hamstrings" || it == "adductors" || it == "abductors" }) add(BodyArea.HIP)
            if ("quadriceps" in primary || jumps) add(BodyArea.KNEE)
            if ("calves" in primary || jumps) add(BodyArea.ANKLE)
        }
    }
}
