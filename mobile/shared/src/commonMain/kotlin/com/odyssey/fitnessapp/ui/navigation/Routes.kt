package com.odyssey.fitnessapp.ui.navigation

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object WorkoutTab
@Serializable data object NutritionTab
@Serializable data object ProgressTab
@Serializable data object ExercisesTab
@Serializable data object ProfileTab

// Screens
@Serializable data object ActiveWorkoutRoute
@Serializable data class WorkoutSummaryRoute(val sessionId: String)
@Serializable data object JourneyRoute
@Serializable data object CalendarRoute
@Serializable data class RoutineEditorRoute(val routineId: String? = null)
@Serializable data object ExercisePickerRoute
@Serializable data class SessionDetailRoute(val sessionId: String)
@Serializable data class ExerciseDetailRoute(val exerciseId: String)
/** [day] is an ISO date, [meal] its wire name. */
@Serializable data class FoodSearchRoute(val day: String, val meal: String)
@Serializable data class MealScanRoute(val day: String, val meal: String)
@Serializable data class CustomFoodRoute(val foodId: String? = null)
@Serializable data object NutritionGoalsRoute
@Serializable data object GoalPlannerRoute
@Serializable data object BodyWeightRoute
@Serializable data object HistoryRoute
@Serializable data object MeasurementsRoute
@Serializable data object MeasurementEntryRoute
@Serializable data class MeasurementTypeRoute(val typeId: String)
@Serializable data object HealthPrivacyRoute
@Serializable data object PhotosRoute
@Serializable data class PhotoRoute(val photoId: String)
@Serializable data class PhotoCompareRoute(val firstId: String, val secondId: String)

/** Key under which the exercise picker hands the chosen id back to the screen that opened it. */
const val PICKED_EXERCISE_KEY = "picked_exercise"
