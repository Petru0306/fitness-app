package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Pending local changes. Items are validated and applied one by one, each in its own
 * transaction, in this order: exercises, routines, sessions, foods, food entries, body weights,
 * deletions — so a routine can reference an exercise (and an entry a food) created in the same
 * push. Null lists are treated as empty.
 */
public record SyncPushRequest(@Size(max = 500) List<SyncExercise> exercises,
                              @Size(max = 500) List<SyncRoutine> routines,
                              @Size(max = 500) List<SyncSession> sessions,
                              @Size(max = 500) List<SyncFood> foods,
                              @Size(max = 500) List<SyncFoodEntry> foodEntries,
                              @Size(max = 500) List<SyncBodyWeight> bodyWeights,
                              @Size(max = 500) List<SyncDeletion> deletions) {

    /** A push without nutrition data. */
    public SyncPushRequest(List<SyncExercise> exercises, List<SyncRoutine> routines, List<SyncSession> sessions,
                           List<SyncDeletion> deletions) {
        this(exercises, routines, sessions, null, null, null, deletions);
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

    public List<SyncDeletion> deletionsOrEmpty() {
        return deletions == null ? List.of() : deletions;
    }
}
