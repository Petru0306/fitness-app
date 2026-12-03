package com.odyssey.fitnessapp.sync;

import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Pending local changes. Items are validated and applied one by one, each in its own
 * transaction, in this order: exercises, routines, sessions, deletions — so a routine can
 * reference an exercise created in the same push. Null lists are treated as empty.
 */
public record SyncPushRequest(@Size(max = 500) List<SyncExercise> exercises,
                              @Size(max = 500) List<SyncRoutine> routines,
                              @Size(max = 500) List<SyncSession> sessions,
                              @Size(max = 500) List<SyncDeletion> deletions) {

    public List<SyncExercise> exercisesOrEmpty() {
        return exercises == null ? List.of() : exercises;
    }

    public List<SyncRoutine> routinesOrEmpty() {
        return routines == null ? List.of() : routines;
    }

    public List<SyncSession> sessionsOrEmpty() {
        return sessions == null ? List.of() : sessions;
    }

    public List<SyncDeletion> deletionsOrEmpty() {
        return deletions == null ? List.of() : deletions;
    }
}
