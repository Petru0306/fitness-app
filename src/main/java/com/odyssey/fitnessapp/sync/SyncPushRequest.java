package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Pending local changes. Items are validated and applied one by one, each in its own
 * transaction, in this order: exercises, routines, sessions, foods, food entries, body weights,
 * measurement types, measurements, photos, training profile, splits, deletions — so a routine can reference an exercise
 * (an entry a food, a measurement its type) created in the same push. Null lists are treated as empty.
 */
public record SyncPushRequest(@Size(max = 500) List<SyncExercise> exercises,
                              @Size(max = 500) List<SyncRoutine> routines,
                              @Size(max = 500) List<SyncSession> sessions,
                              @Size(max = 500) List<SyncFood> foods,
                              @Size(max = 500) List<SyncFoodEntry> foodEntries,
                              @Size(max = 500) List<SyncBodyWeight> bodyWeights,
                              @Size(max = 500) List<SyncMeasurementType> measurementTypes,
                              @Size(max = 500) List<SyncMeasurement> measurements,
                              @Size(max = 500) List<SyncPhoto> photos,
                              @Size(max = 500) List<SyncDeletion> deletions,
                              @Size(max = 1) List<SyncTrainingProfile> trainingProfiles,
                              @Size(max = 500) List<SyncSplit> splits) {

    /** A push without nutrition data. */
    public SyncPushRequest(List<SyncExercise> exercises, List<SyncRoutine> routines, List<SyncSession> sessions,
                           List<SyncDeletion> deletions) {
        this(exercises, routines, sessions, null, null, null, deletions);
    }

    /** A push without progress data. */
    public SyncPushRequest(List<SyncExercise> exercises, List<SyncRoutine> routines, List<SyncSession> sessions,
                           List<SyncFood> foods, List<SyncFoodEntry> foodEntries, List<SyncBodyWeight> bodyWeights,
                           List<SyncDeletion> deletions) {
        this(exercises, routines, sessions, foods, foodEntries, bodyWeights, null, null, null, deletions);
    }

    /** A push without the training profile. */
    public SyncPushRequest(List<SyncExercise> exercises, List<SyncRoutine> routines, List<SyncSession> sessions,
                           List<SyncFood> foods, List<SyncFoodEntry> foodEntries, List<SyncBodyWeight> bodyWeights,
                           List<SyncMeasurementType> measurementTypes, List<SyncMeasurement> measurements,
                           List<SyncPhoto> photos, List<SyncDeletion> deletions) {
        this(exercises, routines, sessions, foods, foodEntries, bodyWeights, measurementTypes, measurements, photos,
                deletions, null);
    }

    /** A push without splits. */
    public SyncPushRequest(List<SyncExercise> exercises, List<SyncRoutine> routines, List<SyncSession> sessions,
                           List<SyncFood> foods, List<SyncFoodEntry> foodEntries, List<SyncBodyWeight> bodyWeights,
                           List<SyncMeasurementType> measurementTypes, List<SyncMeasurement> measurements,
                           List<SyncPhoto> photos, List<SyncDeletion> deletions,
                           List<SyncTrainingProfile> trainingProfiles) {
        this(exercises, routines, sessions, foods, foodEntries, bodyWeights, measurementTypes, measurements, photos,
                deletions, trainingProfiles, null);
    }

    public List<SyncExercise> exercisesOrEmpty() {
        return exercises == null ? List.of() : exercises;
    }

    public List<SyncRoutine> routinesOrEmpty() {
        return routines == null ? List.of() : routines;
    }

    public List<SyncSession> sessionsOrEmpty() {
        return sessions == null ? List.of() : sessions;
    }

    public List<SyncFood> foodsOrEmpty() {
        return foods == null ? List.of() : foods;
    }

    public List<SyncFoodEntry> foodEntriesOrEmpty() {
        return foodEntries == null ? List.of() : foodEntries;
    }

    public List<SyncBodyWeight> bodyWeightsOrEmpty() {
        return bodyWeights == null ? List.of() : bodyWeights;
    }

    public List<SyncMeasurementType> measurementTypesOrEmpty() {
        return measurementTypes == null ? List.of() : measurementTypes;
    }

    public List<SyncMeasurement> measurementsOrEmpty() {
        return measurements == null ? List.of() : measurements;
    }

    public List<SyncPhoto> photosOrEmpty() {
        return photos == null ? List.of() : photos;
    }

    public List<SyncTrainingProfile> trainingProfilesOrEmpty() {
        return trainingProfiles == null ? List.of() : trainingProfiles;
    }

    public List<SyncSplit> splitsOrEmpty() {
        return splits == null ? List.of() : splits;
    }

    public List<SyncDeletion> deletionsOrEmpty() {
        return deletions == null ? List.of() : deletions;
    }
}
