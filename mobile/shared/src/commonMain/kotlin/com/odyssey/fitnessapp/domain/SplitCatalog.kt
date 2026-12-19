package com.odyssey.fitnessapp.domain

/**
 * One exercise slot of a ready-made split: the library exercise it is written for and its target.
 * What replaces it without the equipment is in [SplitCatalog.alternatives].
 */
data class SplitSlot(val exercise: String, val sets: Int, val repsMin: Int, val repsMax: Int)

data class SplitDay(val name: String, val slots: List<SplitSlot>)

/** A ready-made split. [key] is stored with the user's copy, so it never changes. */
data class SplitTemplate(val key: String, val days: List<SplitDay>, val strength: Boolean = false)

/**
 * A stand-in for a slot. [reps]: its own range, when the slot's wouldn't make sense for it (6-8
 * push-ups). [from]: the experience it takes.
 */
data class Alternative(val exercise: String, val reps: IntRange? = null, val from: Experience = Experience.BEGINNER)

/**
 * The ready-made splits, with the exercise lists approved on 2026-12-19, written for about an hour
 * and muscle building (the strength ones aside); [SplitPlanner] fits them to the user. Exercises
 * are named as in the library (predefined names are unique and stable; a test checks them all
 * against the server's migrations).
 */
object SplitCatalog {
    private fun slot(exercise: String, sets: Int, reps: IntRange) = SplitSlot(exercise, sets, reps.first, reps.last)

    private val upperA = SplitDay("Upper A", listOf(
        slot("Bench Press", 4, 6..8),
        slot("Bent Over Barbell Row", 4, 6..10),
        slot("Dumbbell Shoulder Press", 3, 8..12),
        slot("Wide-Grip Lat Pulldown", 3, 8..12),
        slot("Side Lateral Raise", 3, 12..20),
        slot("Barbell Curl", 3, 8..12),
        slot("Tricep Pushdown", 3, 10..15),
    ))
    private val lowerA = SplitDay("Lower A", listOf(
        slot("Squat", 4, 6..8),
        slot("Romanian Deadlift", 3, 8..10),
        slot("Leg Extensions", 3, 10..15),
        slot("Lying Leg Curls", 3, 10..15),
        slot("Standing Calf Raises", 4, 8..12),
        slot("Cable Crunch", 3, 10..15),
    ))
    private val upperB = SplitDay("Upper B", listOf(
        slot("Barbell Incline Bench Press - Medium Grip", 4, 8..10),
        slot("Pull-Up", 4, 6..10),
        slot("Seated Cable Rows", 3, 8..12),
        slot("Cable Crossover", 3, 12..15),
        slot("Face Pull", 3, 12..20),
        slot("Incline Dumbbell Curl", 3, 10..12),
        slot("Cable Rope Overhead Triceps Extension", 3, 10..15),
    ))
    private val lowerB = SplitDay("Lower B", listOf(
        slot("Leg Press", 4, 8..12),
        slot("Barbell Hip Thrust", 3, 8..12),
        slot("Dumbbell Lunges", 3, 10..12),
        slot("Seated Leg Curl", 3, 10..15),
        slot("Seated Calf Raise", 4, 12..15),
        slot("Hanging Leg Raise", 3, 8..15),
    ))
    private val pushA = SplitDay("Push A", listOf(
        slot("Bench Press", 4, 6..8),
        slot("Dumbbell Shoulder Press", 3, 8..12),
        slot("Incline Dumbbell Flyes", 3, 10..15),
        slot("Side Lateral Raise", 3, 12..20),
        slot("Tricep Pushdown", 3, 10..15),
    ))
    private val pullA = SplitDay("Pull A", listOf(
        slot("Bent Over Barbell Row", 4, 6..10),
        slot("Wide-Grip Lat Pulldown", 3, 8..12),
        slot("Face Pull", 3, 12..20),
        slot("Barbell Curl", 3, 8..12),
        slot("Hammer Curls", 3, 10..12),
    ))
    private val pushB = SplitDay("Push B", listOf(
        slot("Overhead Press", 4, 6..8),
        slot("Barbell Incline Bench Press - Medium Grip", 3, 8..10),
        slot("Cable Crossover", 3, 12..15),
        slot("Side Lateral Raise", 3, 12..20),
        slot("Cable Rope Overhead Triceps Extension", 3, 10..15),
    ))
    private val pullB = SplitDay("Pull B", listOf(
        slot("Pull-Up", 4, 6..10),
        slot("Seated Cable Rows", 3, 8..12),
        slot("Reverse Flyes", 3, 12..20),
        slot("Incline Dumbbell Curl", 3, 10..12),
        slot("Barbell Shrug", 3, 10..15),
    ))
    private val fullA = SplitDay("Full Body A", listOf(
        slot("Squat", 3, 6..8),
        slot("Bench Press", 3, 6..8),
        slot("Bent Over Barbell Row", 3, 6..10),
        slot("Side Lateral Raise", 2, 12..20),
        slot("Barbell Curl", 2, 8..12),
        slot("Plank", 2, 30..60),
    ))
    private val fullB = SplitDay("Full Body B", listOf(
        slot("Romanian Deadlift", 3, 8..10),
        slot("Overhead Press", 3, 6..10),
        slot("Wide-Grip Lat Pulldown", 3, 8..12),
        slot("Dumbbell Lunges", 2, 10..12),
        slot("Tricep Pushdown", 2, 10..15),
        slot("Standing Calf Raises", 3, 8..12),
    ))
    private val fullC = SplitDay("Full Body C", listOf(
        slot("Leg Press", 3, 8..12),
        slot("Barbell Incline Bench Press - Medium Grip", 3, 8..10),
        slot("Seated Cable Rows", 3, 8..12),
        slot("Lying Leg Curls", 2, 10..15),
        slot("Face Pull", 2, 12..20),
        slot("Hanging Leg Raise", 2, 8..15),
    ))
    private val strengthDays = listOf(
        SplitDay("Squat", listOf(
            slot("Squat", 5, 3..5),
            slot("Bench Press", 3, 5..8),
            slot("Romanian Deadlift", 3, 6..8),
            slot("Cable Crunch", 3, 10..15),
        )),
        SplitDay("Bench", listOf(
            slot("Bench Press", 5, 3..5),
            slot("Bent Over Barbell Row", 4, 5..8),
            slot("Front Barbell Squat", 3, 5..8),
            slot("Tricep Pushdown", 3, 8..12),
        )),
        SplitDay("Deadlift", listOf(
            slot("Deadlift", 4, 3..5),
            slot("Overhead Press", 3, 5..8),
            slot("Pull-Up", 4, 5..8),
            slot("Hanging Leg Raise", 3, 8..15),
        )),
        SplitDay("Overhead", listOf(
            slot("Overhead Press", 5, 3..5),
            slot("Close-Grip Barbell Bench Press", 3, 5..8),
            slot("Seated Cable Rows", 4, 6..10),
            slot("Barbell Curl", 3, 8..12),
        )),
    )
    private val broDays = listOf(
        SplitDay("Piept", listOf(
            slot("Bench Press", 4, 6..8),
            slot("Barbell Incline Bench Press - Medium Grip", 3, 8..10),
            slot("Incline Dumbbell Flyes", 3, 10..15),
            slot("Cable Crossover", 3, 12..15),
        )),
        SplitDay("Spate", listOf(
            slot("Pull-Up", 4, 6..10),
            slot("Bent Over Barbell Row", 4, 6..10),
            slot("Seated Cable Rows", 3, 8..12),
            slot("Straight-Arm Pulldown", 3, 12..15),
        )),
        SplitDay("Umeri", listOf(
            slot("Overhead Press", 4, 6..8),
            slot("Side Lateral Raise", 4, 12..20),
            slot("Reverse Flyes", 3, 12..20),
            slot("Barbell Shrug", 3, 10..15),
        )),
        lowerA.copy(name = "Picioare"),
        SplitDay("Brațe", listOf(
            slot("Barbell Curl", 3, 8..12),
            slot("Close-Grip Barbell Bench Press", 3, 8..12),
            slot("Incline Dumbbell Curl", 3, 8..12),
            slot("Tricep Pushdown", 3, 8..12),
            slot("Hammer Curls", 3, 8..12),
        )),
    )

    val fullBody2 = SplitTemplate("full_body_2", listOf(fullA, fullB))
    val fullBody3 = SplitTemplate("full_body_3", listOf(fullA, fullB, fullC))
    val upperLower = SplitTemplate("upper_lower", listOf(upperA, lowerA, upperB, lowerB))
    val upperLowerPpl = SplitTemplate("upper_lower_ppl",
        listOf(upperA.copy(name = "Upper"), lowerA.copy(name = "Lower"), pushB.copy(name = "Push"), pullB.copy(name = "Pull"), lowerB.copy(name = "Legs")))
    val pushPullLegs = SplitTemplate("push_pull_legs",
        listOf(pushA, pullA, lowerA.copy(name = "Legs A"), pushB, pullB, lowerB.copy(name = "Legs B")))
    val strength3 = SplitTemplate("strength_3", strengthDays.take(3), strength = true)
    val strength4 = SplitTemplate("strength_4", strengthDays, strength = true)
    val bro = SplitTemplate("bro_split", broDays)

    val all: List<SplitTemplate> = listOf(fullBody2, fullBody3, upperLower, upperLowerPpl, pushPullLegs, strength3, strength4, bro)

    fun byKey(key: String?): SplitTemplate? = all.firstOrNull { it.key == key }

    private fun alt(exercise: String, reps: IntRange? = null, from: Experience = Experience.BEGINNER) = Alternative(exercise, reps, from)

    private val press = listOf(
        alt("Leverage Shoulder Press"),
        alt("Two-Arm Kettlebell Military Press"),
        alt("Shoulder Press - With Bands", 10..20),
        alt("Handstand Push-Ups", 4..10, Experience.ADVANCED),
        alt("Push-Ups With Feet Elevated", 8..20),
    )
    private val legCurl = listOf(
        alt("Stiff-Legged Dumbbell Deadlift"),
        alt("Ball Leg Curl"),
        alt("Romanian Deadlift", 8..12),
        alt("Band Good Morning", 12..20),
        alt("Single Leg Glute Bridge", 10..20),
        alt("Butt Lift (Bridge)", 15..25),
    )
    private val overheadTriceps = listOf(
        alt("Standing Dumbbell Triceps Extension"),
        alt("EZ-Bar Skullcrusher"),
        alt("Standing Overhead Barbell Triceps Extension"),
        alt("Speed Band Overhead Triceps", 12..20),
        alt("Push-Ups - Close Triceps Position", 8..20),
        alt("Bench Dips", 8..20),
    )
    private val abs = listOf(alt("Reverse Crunch", 12..20), alt("Crunches", 15..25))

    /** What takes each exercise's place, best first; the first one the user can do is used. */
    val alternatives: Map<String, List<Alternative>> = mapOf(
        "Bench Press" to listOf(alt("Dumbbell Bench Press"), alt("Machine Bench Press"), alt("Bench Press - With Bands", 10..20), alt("Pushups", 8..20)),
        "Barbell Incline Bench Press - Medium Grip" to listOf(alt("Hammer Grip Incline DB Bench Press"),
            alt("Smith Machine Incline Bench Press"), alt("Push-Ups With Feet Elevated", 8..20), alt("Push-Up Wide", 8..20)),
        "Overhead Press" to listOf(alt("Dumbbell Shoulder Press")) + press,
        "Dumbbell Shoulder Press" to listOf(alt("Overhead Press")) + press,
        "Close-Grip Barbell Bench Press" to listOf(alt("Dip Machine"), alt("Push-Ups - Close Triceps Position", 8..20)),
        "Incline Dumbbell Flyes" to listOf(alt("Incline Cable Flye"), alt("Butterfly"), alt("Cross Over - With Bands", 12..20), alt("Push-Up Wide", 8..20)),
        "Cable Crossover" to listOf(alt("Butterfly"), alt("Dumbbell Flyes"), alt("Cross Over - With Bands", 12..20), alt("Push-Up Wide", 8..20)),
        "Bent Over Barbell Row" to listOf(alt("One-Arm Dumbbell Row"), alt("One-Arm Kettlebell Row"), alt("Seated Cable Rows"),
            alt("Smith Machine Bent Over Row"), alt("Inverted Row", 6..15)),
        "Seated Cable Rows" to listOf(alt("One-Arm Dumbbell Row"), alt("Bent Over Two-Dumbbell Row"), alt("Two-Arm Kettlebell Row"),
            alt("Bent Over Barbell Row"), alt("Inverted Row", 6..15)),
        // Someone starting out rarely has six clean pull-ups: the pulldown first, if there is one.
        "Pull-Up" to listOf(alt("Wide-Grip Lat Pulldown", 8..12), alt("Chin-Up", 4..10), alt("Bent Over Two-Dumbbell Row", 8..12),
            alt("Two-Arm Kettlebell Row", 8..12), alt("Bent Over Barbell Row", 8..12)),
        "Wide-Grip Lat Pulldown" to listOf(alt("Pull-Up", 5..12), alt("Chin-Up", 4..10), alt("Bent Over Two-Dumbbell Row"),
            alt("Two-Arm Kettlebell Row"), alt("Bent Over Barbell Row")),
        "Straight-Arm Pulldown" to listOf(alt("Straight-Arm Dumbbell Pullover")),
        "Barbell Shrug" to listOf(alt("Dumbbell Shrug"), alt("Cable Shrugs"), alt("Upright Row - With Bands", 12..20)),
        "Face Pull" to listOf(alt("Reverse Flyes"), alt("Reverse Machine Flyes"), alt("Band Pull Apart", 15..25)),
        "Reverse Flyes" to listOf(alt("Face Pull"), alt("Reverse Machine Flyes"), alt("Band Pull Apart", 15..25)),
        "Side Lateral Raise" to listOf(alt("Cable Seated Lateral Raise"), alt("Lateral Raise - With Bands", 12..20)),
        "Barbell Curl" to listOf(alt("Dumbbell Bicep Curl"), alt("EZ-Bar Curl"), alt("Standing Biceps Cable Curl"), alt("Chin-Up", 4..10)),
        "Incline Dumbbell Curl" to listOf(alt("EZ-Bar Curl"), alt("Standing Biceps Cable Curl"), alt("Barbell Curl"), alt("Chin-Up", 4..10)),
        "Hammer Curls" to listOf(alt("Cable Hammer Curls - Rope Attachment"), alt("Reverse Barbell Curl")),
        "Tricep Pushdown" to listOf(alt("Standing Dumbbell Triceps Extension"), alt("EZ-Bar Skullcrusher"), alt("Band Skull Crusher", 12..20),
            alt("Bench Dips", 8..20)),
        "Cable Rope Overhead Triceps Extension" to overheadTriceps,
        "Squat" to listOf(alt("Dumbbell Squat", 8..12), alt("Goblet Squat", 8..12), alt("Smith Machine Squat"), alt("Leg Press", 8..12),
            alt("Bodyweight Squat", 15..25)),
        "Front Barbell Squat" to listOf(alt("Goblet Squat", 8..12), alt("Dumbbell Squat", 8..12)),
        "Leg Press" to listOf(alt("Dumbbell Squat"), alt("Goblet Squat"), alt("Squat", 6..10), alt("Bodyweight Squat", 15..25)),
        "Leg Extensions" to listOf(alt("Split Squat with Dumbbells", 8..12), alt("Barbell Lunge", 8..12), alt("Bodyweight Walking Lunge", 10..20)),
        "Dumbbell Lunges" to listOf(alt("Barbell Lunge"), alt("Bodyweight Walking Lunge", 10..20)),
        "Romanian Deadlift" to listOf(alt("Stiff-Legged Dumbbell Deadlift"), alt("Kettlebell One-Legged Deadlift"),
            alt("Band Good Morning", 12..20), alt("Single Leg Glute Bridge", 10..20)),
        "Deadlift" to listOf(alt("Stiff-Legged Dumbbell Deadlift", 8..12), alt("Kettlebell One-Legged Deadlift", 8..12)),
        "Barbell Hip Thrust" to listOf(alt("Single Leg Glute Bridge", 10..20), alt("Butt Lift (Bridge)", 15..25)),
        "Lying Leg Curls" to listOf(alt("Seated Leg Curl")) + legCurl,
        "Seated Leg Curl" to listOf(alt("Lying Leg Curls")) + legCurl,
        "Standing Calf Raises" to listOf(alt("Standing Dumbbell Calf Raise", 10..15), alt("Standing Barbell Calf Raise"), alt("Calf Raises - With Bands", 15..25)),
        "Seated Calf Raise" to listOf(alt("Dumbbell Seated One-Leg Calf Raise"), alt("Barbell Seated Calf Raise"), alt("Calf Raises - With Bands", 15..25)),
        "Cable Crunch" to abs,
        "Hanging Leg Raise" to abs,
    )

    /** Pull-ups and the like: not possible without somewhere to hang, whatever the library's equipment says. */
    val hanging: Set<String> = setOf("Pull-Up", "Chin-Up", "Hanging Leg Raise")

    /** Takes a bar at hip height: a racked barbell or a low pull-up bar. */
    const val INVERTED_ROW = "Inverted Row"

    /** "Reps" are seconds held. */
    val held: Set<String> = setOf("Plank")

    /** Written with a first choice that takes some experience (see [alternatives]). */
    val firstChoiceFrom: Map<String, Experience> = mapOf("Pull-Up" to Experience.INTERMEDIATE)
}
