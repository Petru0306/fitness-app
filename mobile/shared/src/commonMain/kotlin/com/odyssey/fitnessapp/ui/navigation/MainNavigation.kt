package com.odyssey.fitnessapp.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import com.odyssey.fitnessapp.ui.components.rememberHaptics
import com.odyssey.fitnessapp.ui.progress.CalendarScreen
import com.odyssey.fitnessapp.ui.progress.CalendarViewModel
import com.odyssey.fitnessapp.ui.progress.JourneyScreen
import com.odyssey.fitnessapp.ui.progress.JourneyViewModel
import com.odyssey.fitnessapp.ui.theme.Motion
import com.odyssey.fitnessapp.ui.theme.Odyssey
import com.odyssey.fitnessapp.ui.theme.Palette
import com.odyssey.fitnessapp.ui.theme.Space
import com.odyssey.fitnessapp.ui.workout.WorkoutSummaryScreen
import com.odyssey.fitnessapp.ui.workout.WorkoutSummaryViewModel
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.odyssey.fitnessapp.AppContainer
import com.odyssey.fitnessapp.domain.Meal
import com.odyssey.fitnessapp.ui.nutrition.BodyWeightScreen
import com.odyssey.fitnessapp.ui.nutrition.BodyWeightViewModel
import com.odyssey.fitnessapp.ui.nutrition.CustomFoodScreen
import com.odyssey.fitnessapp.ui.nutrition.CustomFoodViewModel
import com.odyssey.fitnessapp.ui.nutrition.FoodSearchScreen
import com.odyssey.fitnessapp.ui.nutrition.FoodSearchViewModel
import com.odyssey.fitnessapp.ui.nutrition.capture.CaptureStart
import com.odyssey.fitnessapp.ui.nutrition.capture.MealCaptureScreen
import com.odyssey.fitnessapp.ui.nutrition.capture.MealCaptureViewModel
import com.odyssey.fitnessapp.ui.profile.HealthPrivacyScreen
import com.odyssey.fitnessapp.ui.nutrition.GoalPlannerScreen
import com.odyssey.fitnessapp.ui.nutrition.GoalPlannerViewModel
import com.odyssey.fitnessapp.ui.nutrition.GoalsScreen
import com.odyssey.fitnessapp.ui.nutrition.GoalsViewModel
import com.odyssey.fitnessapp.ui.nutrition.NutritionScreen
import com.odyssey.fitnessapp.ui.nutrition.NutritionViewModel
import kotlinx.datetime.LocalDate
import com.odyssey.fitnessapp.ui.Strings
import com.odyssey.fitnessapp.ui.components.AppIcons
import com.odyssey.fitnessapp.ui.history.HistoryScreen
import com.odyssey.fitnessapp.ui.history.HistoryViewModel
import com.odyssey.fitnessapp.ui.history.SessionDetailScreen
import com.odyssey.fitnessapp.ui.history.SessionDetailViewModel
import com.odyssey.fitnessapp.ui.library.ExerciseDetailScreen
import com.odyssey.fitnessapp.ui.library.ExerciseDetailViewModel
import com.odyssey.fitnessapp.ui.library.ExerciseInfoSheet
import com.odyssey.fitnessapp.ui.library.ExercisePickerScreen
import com.odyssey.fitnessapp.ui.library.LibraryScreen
import com.odyssey.fitnessapp.ui.library.LibraryViewModel
import com.odyssey.fitnessapp.ui.profile.ConnectionsScreen
import com.odyssey.fitnessapp.ui.profile.ConnectionsViewModel
import com.odyssey.fitnessapp.ui.profile.ProfileScreen
import com.odyssey.fitnessapp.ui.progress.MeasurementEntryScreen
import com.odyssey.fitnessapp.ui.progress.MeasurementTypeScreen
import com.odyssey.fitnessapp.ui.progress.MeasurementsScreen
import com.odyssey.fitnessapp.ui.progress.MeasurementsViewModel
import com.odyssey.fitnessapp.ui.progress.PhotoCompareScreen
import com.odyssey.fitnessapp.ui.progress.PhotoViewScreen
import com.odyssey.fitnessapp.ui.progress.PhotosScreen
import com.odyssey.fitnessapp.ui.progress.PhotosViewModel
import com.odyssey.fitnessapp.ui.progress.ProgressScreen
import com.odyssey.fitnessapp.ui.progress.ProgressViewModel
import com.odyssey.fitnessapp.ui.profile.ProfileViewModel
import com.odyssey.fitnessapp.ui.profile.TrainingProfileScreen
import com.odyssey.fitnessapp.ui.profile.TrainingProfileViewModel
import com.odyssey.fitnessapp.ui.routine.RoutineEditorScreen
import com.odyssey.fitnessapp.ui.routine.RoutineEditorViewModel
import com.odyssey.fitnessapp.domain.SplitCatalog
import com.odyssey.fitnessapp.ui.split.SplitDetailScreen
import com.odyssey.fitnessapp.ui.split.SplitDetailViewModel
import com.odyssey.fitnessapp.ui.split.SplitPreviewScreen
import com.odyssey.fitnessapp.ui.split.SplitPreviewViewModel
import com.odyssey.fitnessapp.ui.split.SplitsScreen
import com.odyssey.fitnessapp.ui.split.SplitsViewModel
import com.odyssey.fitnessapp.ui.workout.ActiveWorkoutScreen
import com.odyssey.fitnessapp.ui.workout.ActiveWorkoutViewModel
import com.odyssey.fitnessapp.ui.workout.WorkoutHomeScreen
import com.odyssey.fitnessapp.ui.workout.WorkoutHomeViewModel

private data class Tab(val route: Any, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(WorkoutTab, Strings.tabWorkout, AppIcons.Helmet),
    Tab(NutritionTab, Strings.tabNutrition, AppIcons.Amphora),
    Tab(ProgressTab, Strings.tabProgress, AppIcons.Sail),
    Tab(ExercisesTab, Strings.tabExercises, AppIcons.Column),
    Tab(ProfileTab, Strings.tabProfile, AppIcons.Person),
)

/** The signed-in app: five tabs, plus full-screen flows (workout, editor, details) on top of them. */
@Composable
fun MainNavigation(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onTab = tabs.any { tab -> destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true }

    val haptics = rememberHaptics()
    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = onTab,
                enter = slideInVertically(tween(Motion.MEDIUM, easing = Motion.Settle)) { it } + fadeIn(tween(Motion.MEDIUM)),
                exit = slideOutVertically(tween(Motion.FAST, easing = Motion.Leave)) { it } + fadeOut(tween(Motion.FAST)),
            ) {
                Column {
                    HorizontalDivider(color = Odyssey.hairline)
                    // Side insets keep the outer labels ("Antrenament", "Profil") off the screen edges;
                    // inside the Surface, so the bar's background still spans the full width.
                    NavigationBar(
                        containerColor = Palette.Deep,
                        tonalElevation = 0.dp,
                        windowInsets = NavigationBarDefaults.windowInsets.add(WindowInsets(left = Space.sm, right = Space.sm)),
                    ) {
                        tabs.forEach { tab ->
                            val selected = destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) haptics.tick()
                                    navController.openTab(tab.route)
                                },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { TabLabel(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Palette.Bronze,
                                    selectedTextColor = Palette.Marble,
                                    indicatorColor = Palette.BronzeShadow,
                                    unselectedIconColor = Palette.Fog,
                                    unselectedTextColor = Palette.Fog,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = WorkoutTab,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Screens arrive with a short fade and a small push from the side; tabs only fade.
            enterTransition = { fadeIn(tween(Motion.MEDIUM)) + slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Settle)) { it / 12 } },
            exitTransition = { fadeOut(tween(Motion.FAST)) },
            popEnterTransition = { fadeIn(tween(Motion.MEDIUM)) },
            popExitTransition = { fadeOut(tween(Motion.FAST)) + slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Leave)) { it / 12 } },
        ) {
            composable<WorkoutTab> {
                WorkoutHomeScreen(
                    viewModel = viewModel { WorkoutHomeViewModel(container.routines, container.splits, container.workouts, container.sync) },
                    onOpenWorkout = { navController.navigate(ActiveWorkoutRoute) { launchSingleTop = true } },
                    onEditRoutine = { navController.navigate(RoutineEditorRoute(it)) },
                    onOpenJourney = { navController.navigate(JourneyRoute) },
                    onOpenSplits = { navController.navigate(SplitsRoute) },
                    onOpenSplit = { navController.navigate(SplitDetailRoute(it)) },
                    onOpenTemplate = { navController.navigate(SplitPreviewRoute(it)) },
                )
            }
            composable<SplitsRoute> {
                SplitsScreen(
                    viewModel = viewModel { SplitsViewModel(container.splits, container.sync) },
                    onOpenSplit = { navController.navigate(SplitDetailRoute(it)) },
                    onOpenTemplate = { navController.navigate(SplitPreviewRoute(it)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<SplitPreviewRoute> { entry ->
                val template = SplitCatalog.byKey(entry.toRoute<SplitPreviewRoute>().template) ?: return@composable
                SplitPreviewScreen(
                    viewModel = viewModel { SplitPreviewViewModel(template, container.splits, container.trainingProfiles, container.sync) },
                    // It's the active split now: back to the start card, which offers its first day.
                    onAdopted = { navController.popBackStack<WorkoutTab>(inclusive = false) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<SplitDetailRoute> { entry ->
                val splitId = entry.toRoute<SplitDetailRoute>().splitId
                SplitDetailScreen(
                    viewModel = viewModel { SplitDetailViewModel(splitId, container.splits, container.routines, container.sync) },
                    onEditRoutine = { navController.navigate(RoutineEditorRoute(it)) },
                    onNewRoutine = { navController.navigate(RoutineEditorRoute(splitId = splitId)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<NutritionTab> {
                NutritionScreen(
                    viewModel = viewModel { NutritionViewModel(container.nutrition, container.bodyWeight, container.profile, container.sync, container.health,
                        container.workouts) },
                    onAddFood = { day, meal -> navController.navigate(FoodSearchRoute(day.toString(), meal.wire)) },
                    onScan = { day, meal -> navController.navigate(MealCaptureRoute(day.toString(), meal.wire, CaptureStart.CAMERA.wire)) },
                    onEditGoals = { navController.navigate(NutritionGoalsRoute) },
                    onOpenBodyWeight = { navController.navigate(BodyWeightRoute) },
                )
            }
            composable<FoodSearchRoute> { entry ->
                val route = entry.toRoute<FoodSearchRoute>()
                FoodSearchScreen(
                    viewModel = viewModel {
                        FoodSearchViewModel(LocalDate.parse(route.day), Meal.fromWire(route.meal), container.foods,
                            container.nutrition, container.auth, container.sync)
                    },
                    onCapture = { start, meal -> navController.navigate(MealCaptureRoute(route.day, meal.wire, start.wire)) },
                    onNewFood = { navController.navigate(CustomFoodRoute()) },
                    onEditFood = { navController.navigate(CustomFoodRoute(it)) },
                    onDone = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<MealCaptureRoute>(
                // The camera rises from below and sinks back, like a sheet.
                enterTransition = { slideInVertically(tween(Motion.SLOW, easing = Motion.Settle)) { it / 6 } + fadeIn(tween(Motion.MEDIUM)) },
                popExitTransition = { slideOutVertically(tween(Motion.MEDIUM, easing = Motion.Leave)) { it / 6 } + fadeOut(tween(Motion.FAST)) },
            ) { entry ->
                val route = entry.toRoute<MealCaptureRoute>()
                MealCaptureScreen(
                    viewModel = viewModel {
                        MealCaptureViewModel(LocalDate.parse(route.day), Meal.fromWire(route.meal), CaptureStart.fromWire(route.start),
                            container.mealScans, container.foods, container.nutrition, container.auth, container.sync)
                    },
                    // Back to the day, past the "add food" screen the capture may have been opened from.
                    onDone = { navController.popBackStack<NutritionTab>(inclusive = false) },
                    onClose = { navController.popBackStack() },
                    onSearchInstead = { meal ->
                        if (navController.previousBackStackEntry?.destination?.hasRoute(FoodSearchRoute::class) == true) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(FoodSearchRoute(route.day, meal.wire)) {
                                popUpTo<MealCaptureRoute> { inclusive = true }
                            }
                        }
                    },
                    onCreateFood = { name, brand -> navController.navigate(CustomFoodRoute(name = name, brand = brand)) },
                )
            }
            composable<CustomFoodRoute> { entry ->
                val route = entry.toRoute<CustomFoodRoute>()
                CustomFoodScreen(
                    viewModel = viewModel { CustomFoodViewModel(route.foodId, container.foods, container.sync, route.name, route.brand) },
                    onDone = { navController.popBackStack() },
                )
            }
            composable<NutritionGoalsRoute> {
                GoalsScreen(
                    viewModel = viewModel { GoalsViewModel(container.nutrition, container.auth) },
                    onDone = { navController.popBackStack() },
                    onOpenPlanner = { navController.navigate(GoalPlannerRoute) },
                )
            }
            composable<GoalPlannerRoute> {
                GoalPlannerScreen(
                    viewModel = viewModel {
                        GoalPlannerViewModel(container.goalPlan, container.nutrition, container.bodyWeight, container.workouts,
                            container.profile, container.auth, container.trainingProfiles, container.sync)
                    },
                    onBack = { navController.popBackStack() },
                    // The targets are set: back to the day, past the hand-written form.
                    onApplied = { navController.popBackStack(NutritionGoalsRoute, inclusive = true) },
                )
            }
            composable<BodyWeightRoute> {
                BodyWeightScreen(
                    viewModel = viewModel { BodyWeightViewModel(container.bodyWeight, container.nutrition, container.profile, container.sync) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<ProgressTab> {
                ProgressScreen(
                    viewModel = viewModel { ProgressViewModel(container.workouts, container.nutrition, container.profile, container.health,
                        container.trainingProfiles) },
                    onOpenHistory = { navController.navigate(HistoryRoute) },
                    onOpenBodyWeight = { navController.navigate(BodyWeightRoute) },
                    onOpenMeasurements = { navController.navigate(MeasurementsRoute) },
                    onOpenPhotos = { navController.navigate(PhotosRoute) },
                    onOpenJourney = { navController.navigate(JourneyRoute) },
                    onOpenCalendar = { navController.navigate(CalendarRoute) },
                    onOpenSession = { navController.navigate(SessionDetailRoute(it)) },
                )
            }
            composable<CalendarRoute> {
                CalendarScreen(
                    viewModel = viewModel { CalendarViewModel(container.workouts, container.nutrition, container.profile) },
                    onBack = { navController.popBackStack() },
                    onOpenSession = { navController.navigate(SessionDetailRoute(it)) },
                )
            }
            composable<JourneyRoute> {
                JourneyScreen(
                    viewModel = viewModel { JourneyViewModel(container.workouts) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<WorkoutSummaryRoute> { entry ->
                val route = entry.toRoute<WorkoutSummaryRoute>()
                WorkoutSummaryScreen(
                    viewModel = viewModel { WorkoutSummaryViewModel(route.sessionId, container.workouts, container.profile,
                        container.trainingProfiles, container.bodyWeight, container.health) },
                    onDone = { navController.popBackStack() },
                )
            }
            composable<HistoryRoute> {
                HistoryScreen(
                    viewModel = viewModel { HistoryViewModel(container.workouts, container.profile) },
                    onOpen = { navController.navigate(SessionDetailRoute(it)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<MeasurementsRoute> {
                MeasurementsScreen(
                    viewModel = measurementsViewModel(container),
                    onLog = { navController.navigate(MeasurementEntryRoute) },
                    onOpenType = { navController.navigate(MeasurementTypeRoute(it)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<MeasurementEntryRoute> {
                MeasurementEntryScreen(measurementsViewModel(container), onDone = { navController.popBackStack() })
            }
            composable<MeasurementTypeRoute> { entry ->
                val route = entry.toRoute<MeasurementTypeRoute>()
                MeasurementTypeScreen(measurementsViewModel(container), route.typeId, onBack = { navController.popBackStack() })
            }
            composable<PhotosRoute> {
                PhotosScreen(
                    viewModel = photosViewModel(container),
                    onOpen = { navController.navigate(PhotoRoute(it)) },
                    onCompare = { a, b -> navController.navigate(PhotoCompareRoute(a, b)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<PhotoRoute> { entry ->
                val route = entry.toRoute<PhotoRoute>()
                PhotoViewScreen(photosViewModel(container), route.photoId, onBack = { navController.popBackStack() })
            }
            composable<PhotoCompareRoute> { entry ->
                val route = entry.toRoute<PhotoCompareRoute>()
                PhotoCompareScreen(photosViewModel(container), route.firstId, route.secondId, onBack = { navController.popBackStack() })
            }
            composable<ExercisesTab> {
                LibraryScreen(
                    viewModel = viewModel { LibraryViewModel(container.exercises, container.sync) },
                    onExerciseClick = { navController.navigate(ExerciseDetailRoute(it)) },
                )
            }
            composable<ProfileTab> {
                ProfileScreen(
                    viewModel = viewModel { ProfileViewModel(container.profile, container.auth, container.sync, container.syncEngine, container.trainingProfiles, container.workouts) },
                    health = container.health,
                    onOpenTrainingProfile = { navController.navigate(TrainingProfileRoute) },
                    onOpenHealthPrivacy = { navController.navigate(HealthPrivacyRoute) },
                    onOpenConnections = { navController.navigate(ConnectionsRoute) },
                )
            }
            composable<TrainingProfileRoute> {
                TrainingProfileScreen(
                    viewModel = viewModel { TrainingProfileViewModel(container.trainingProfiles, container.profile, container.sync) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<ConnectionsRoute> {
                ConnectionsScreen(
                    viewModel = viewModel { ConnectionsViewModel(container.api, container.auth) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<HealthPrivacyRoute> {
                HealthPrivacyScreen(onBack = { navController.popBackStack() })
            }
            composable<ActiveWorkoutRoute> { entry ->
                val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_EXERCISE_KEY, null).collectAsStateWithLifecycle()
                ActiveWorkoutScreen(
                    viewModel = viewModel {
                        ActiveWorkoutViewModel(container.workouts, container.profile, container.trainingProfiles,
                            container.restTimer, container.sync)
                    },
                    pickedExerciseId = picked,
                    onPickedExerciseConsumed = { entry.savedStateHandle[PICKED_EXERCISE_KEY] = null },
                    onPickExercise = { navController.navigate(ExercisePickerRoute) },
                    exerciseInfo = { exerciseId, onDismiss ->
                        ExerciseInfoSheet(
                            viewModel = viewModel(key = "exercise-info-$exerciseId") {
                                ExerciseDetailViewModel(exerciseId, container.exercises, container.workouts, container.profile,
                                    container.trainingProfiles)
                            },
                            onDismiss = onDismiss,
                            onOpenDetails = {
                                onDismiss()
                                navController.navigate(ExerciseDetailRoute(exerciseId))
                            },
                        )
                    },
                    mediaUrls = container.exercises::mediaUrls,
                    thumbnailUrl = container.exerciseMedia::url,
                    onFinished = { sessionId ->
                        navController.navigate(WorkoutSummaryRoute(sessionId)) {
                            popUpTo<ActiveWorkoutRoute> { inclusive = true }
                        }
                    },
                    onClose = { navController.popBackStack() },
                )
            }
            composable<RoutineEditorRoute> { entry ->
                val route = entry.toRoute<RoutineEditorRoute>()
                val viewModel = viewModel {
                    RoutineEditorViewModel(route.routineId, container.routines, container.exercises, container.sync,
                        container.splits, route.splitId)
                }
                val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_EXERCISE_KEY, null).collectAsStateWithLifecycle()
                LaunchedEffect(picked) {
                    picked?.let {
                        viewModel.addExercise(it)
                        entry.savedStateHandle[PICKED_EXERCISE_KEY] = null
                    }
                }
                RoutineEditorScreen(
                    viewModel = viewModel,
                    onPickExercise = { navController.navigate(ExercisePickerRoute) },
                    onExerciseInfo = { navController.navigate(ExerciseDetailRoute(it)) },
                    onDone = { navController.popBackStack() },
                )
            }
            composable<ExercisePickerRoute> {
                ExercisePickerScreen(
                    viewModel = viewModel { LibraryViewModel(container.exercises, container.sync) },
                    onPicked = { id ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(PICKED_EXERCISE_KEY, id)
                        navController.popBackStack()
                    },
                    onInfo = { navController.navigate(ExerciseDetailRoute(it)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<SessionDetailRoute> { entry ->
                val route = entry.toRoute<SessionDetailRoute>()
                SessionDetailScreen(
                    viewModel = viewModel { SessionDetailViewModel(route.sessionId, container.workouts, container.profile, container.sync, container.health) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<ExerciseDetailRoute> { entry ->
                val route = entry.toRoute<ExerciseDetailRoute>()
                ExerciseDetailScreen(
                    viewModel = viewModel {
                        ExerciseDetailViewModel(route.exerciseId, container.exercises, container.workouts, container.profile,
                                    container.trainingProfiles)
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun measurementsViewModel(container: AppContainer) = viewModel {
    MeasurementsViewModel(container.measurements, container.profile, container.sync, container.workouts::today)
}

@Composable
private fun photosViewModel(container: AppContainer) = viewModel {
    PhotosViewModel(container.photos, container.auth, container.sync, container.workouts::today)
}

/** Standard bottom-navigation behaviour: one copy of each tab, state kept when switching. */
private fun NavHostController.openTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * A tab's name on one line: five tabs share a narrow iPhone (about 75 pt each), where
 * "Antrenament" at the usual size would wrap. It shrinks a step at a time only when it doesn't fit.
 */
@Composable
private fun TabLabel(text: String) {
    BasicText(
        text,
        style = MaterialTheme.typography.labelMedium.copy(color = LocalContentColor.current, letterSpacing = 0.sp),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
    )
}
