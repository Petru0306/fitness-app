package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.exercise.MuscleGroupResponse;
import com.odyssey.fitnessapp.user.UserResponse;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Changes since the requested cursor. Exercises, routines, sessions, custom foods, food entries,
 * body weights, measurement types (predefined + custom), measurements, photos and splits are full entities and replace the local copy; {@code deletions} lists entities
 * to remove locally. Muscle groups, personal records and nutrition goals are always complete
 * (small, and records are recomputed server-side), so the client replaces them wholesale. {@code trainingProfile} is the current one, or null if never filled in.
 *
 * @param cursor pass as {@code since} on the next pull. It deliberately overlaps the previous
 *               window a little, so the client may receive an unchanged item twice; applying a
 *               pulled aggregate must therefore be idempotent (upsert by id).
 */
public record SyncPullResponse(OffsetDateTime cursor,
                               UserResponse user,
                               List<MuscleGroupResponse> muscleGroups,
                               List<SyncExercise> exercises,
                               List<SyncRoutine> routines,
                               List<SyncSession> sessions,
                               List<SyncPersonalRecord> personalRecords,
                               List<SyncFood> foods,
                               List<SyncFoodEntry> foodEntries,
                               List<SyncBodyWeight> bodyWeights,
                               List<SyncNutritionGoal> nutritionGoals,
                               List<SyncMeasurementType> measurementTypes,
                               List<SyncMeasurement> measurements,
                               List<SyncPhoto> photos,
                               List<SyncDeletion> deletions,
                               SyncTrainingProfile trainingProfile,
                               List<SyncSplit> splits) {
}
