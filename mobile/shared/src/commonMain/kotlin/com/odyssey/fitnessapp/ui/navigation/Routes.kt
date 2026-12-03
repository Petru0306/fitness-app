package com.odyssey.fitnessapp.ui.navigation

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object WorkoutTab
@Serializable data object HistoryTab
@Serializable data object ExercisesTab
@Serializable data object ProfileTab

// Screens
@Serializable data object ActiveWorkoutRoute
@Serializable data class RoutineEditorRoute(val routineId: String? = null)
@Serializable data object ExercisePickerRoute
@Serializable data class SessionDetailRoute(val sessionId: String)
@Serializable data class ExerciseDetailRoute(val exerciseId: String)

/** Key under which the exercise picker hands the chosen id back to the screen that opened it. */
const val PICKED_EXERCISE_KEY = "picked_exercise"
