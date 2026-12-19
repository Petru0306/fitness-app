package com.odyssey.fitnessapp.domain

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.days

// The daily-targets questionnaire. The server computes the targets (GoalPlanner.java), optionally
// after the AI coach reads the user's description; the phone only collects the answers, keeps a
// copy to prefill the next time, and shows the proposal. Enum names are the API's.

enum class Sex { MALE, FEMALE }

enum class Occupation { SEDENTARY, STANDING, PHYSICAL }

enum class BodyGoal { LOSE_FAT, RECOMP, MAINTAIN, BUILD_MUSCLE }

enum class Pace { SLOW, MODERATE, FAST }

enum class CarbPreference { BALANCED, HIGHER_CARB, LOWER_CARB }

/**
 * Answers so far, in kg and cm whatever the display unit. [decideForMe] = the goal is left to the
 * AI coach, from [description].
 */
@Serializable
data class GoalAnswers(
    val goal: BodyGoal? = null,
    val decideForMe: Boolean = false,
    val description: String = "",
    val sex: Sex? = null,
    val age: Int? = null,
    /** ISO date; [age] follows from it. */
    val birthDate: String? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    val occupation: Occupation? = null,
    val sessionsPerWeek: Int? = null,
    val minutesPerSession: Int? = null,
    val pace: Pace? = null,
    val targetWeightKg: Double? = null,
    val carbPreference: CarbPreference? = null,
)

enum class GoalStep { GOAL, BODY, BODY_FAT, ACTIVITY, TRAINING, PACE, EATING }

object GoalQuestionnaireRules {
    const val MAX_DESCRIPTION = 1000
    val AGE = 14..100
    val HEIGHT_CM = 120.0..230.0
    val WEIGHT_KG = 30.0..300.0
    val SESSIONS = 0..14
    val MINUTES = 0..240
    val MINUTE_CHOICES = listOf(30, 45, 60, 75, 90, 120)

    /**
     * Body-fat choices shown as ranges (the middle of each is sent): most people only know it
     * roughly, from a smart scale or a picture chart.
     */
    fun bodyFatChoices(sex: Sex?): List<Double> =
        if (sex == Sex.FEMALE) listOf(18.0, 23.0, 28.0, 33.0, 40.0) else listOf(10.0, 15.0, 20.0, 25.0, 32.0)

    /**
     * The steps for these answers. Pace only for a goal that changes weight; with the goal left to
     * the coach it chooses the pace too. [trainingKnown]: how often and how long was just answered
     * (onboarding), so it isn't asked twice.
     */
    fun steps(answers: GoalAnswers, trainingKnown: Boolean = false): List<GoalStep> = GoalStep.entries.filter {
        when (it) {
            GoalStep.PACE -> !answers.decideForMe && (answers.goal == BodyGoal.LOSE_FAT || answers.goal == BodyGoal.BUILD_MUSCLE)
            GoalStep.TRAINING -> !trainingKnown
            else -> true
        }
    }

    fun canContinue(step: GoalStep, a: GoalAnswers): Boolean = when (step) {
        GoalStep.GOAL -> a.description.length <= MAX_DESCRIPTION &&
            if (a.decideForMe) a.description.isNotBlank() else a.goal != null
        GoalStep.BODY -> a.sex != null && a.age in AGE && a.heightCm?.let { it in HEIGHT_CM } == true &&
            a.weightKg?.let { it in WEIGHT_KG } == true
        GoalStep.BODY_FAT -> true
        GoalStep.ACTIVITY -> a.occupation != null
        GoalStep.TRAINING -> a.sessionsPerWeek in SESSIONS && a.minutesPerSession in MINUTES
        GoalStep.PACE -> a.pace != null && (a.targetWeightKg == null || a.targetWeightKg in WEIGHT_KG)
        GoalStep.EATING -> true
    }

    fun complete(a: GoalAnswers): Boolean = steps(a).all { canContinue(it, a) }

    /** Expected loss a week at this pace, kg (the share of body weight the server uses). */
    fun weeklyLossKg(weightKg: Double, pace: Pace): Double = weightKg * when (pace) {
        Pace.SLOW -> 0.0025
        Pace.MODERATE -> 0.005
        Pace.FAST -> 0.0075
    }

    /**
     * Training from the last 4 weeks of finished workouts: sessions a week (rounded) and the
     * typical length, to the nearest 15 minutes. Null without any workout in that time.
     */
    fun trainingFromHistory(workouts: List<Pair<Instant, Instant>>, now: Instant): Pair<Int, Int>? {
        val recent = workouts.filter { (start, end) -> start >= now - 28.days && end > start }
        if (recent.isEmpty()) return null
        val sessions = (recent.size / 4.0).roundToInt().coerceIn(1, 14)
        val minutes = recent.map { (start, end) -> (end - start).inWholeMinutes }.sorted()
        val median = minutes[minutes.size / 2]
        val rounded = ((median / 15.0).roundToInt() * 15).coerceIn(15, 240)
        return sessions to rounded
    }

    /**
     * A new questionnaire: the previous answers if any (goal and description asked again), else what
     * the phone knows. The training [profile] is the current truth about sex, birth date and height;
     * how much they train comes from [training] (what they really did) before what they planned.
     * Age is only ever computed from a birth date, so an age typed long ago doesn't linger.
     */
    fun prefill(
        previous: GoalAnswers?,
        latestWeightKg: Double?,
        training: Pair<Int, Int>?,
        profile: TrainingProfile? = null,
        today: LocalDate? = null,
    ): GoalAnswers {
        val base = previous?.copy(goal = null, decideForMe = false, description = "", pace = null, targetWeightKg = null)
            ?: GoalAnswers()
        val birthDate = profile?.birthDate ?: base.birthDate?.let(LocalDate::parse)
        return base.copy(
            sex = profile?.sex ?: base.sex,
            birthDate = birthDate?.toString(),
            age = if (birthDate != null && today != null) TrainingProfileRules.ageOn(birthDate, today) else null,
            heightCm = profile?.heightCm ?: base.heightCm,
            weightKg = latestWeightKg ?: base.weightKg,
            sessionsPerWeek = training?.first ?: profile?.daysPerWeek ?: base.sessionsPerWeek,
            minutesPerSession = training?.second ?: profile?.sessionMinutes ?: base.minutesPerSession,
        )
    }
}
