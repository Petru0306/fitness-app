package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

@Entity
@Table(name = "routine_exercises")
public class RoutineExercise {

    /** Assigned (client-generated when synced), see {@link com.odyssey.fitnessapp.common.SyncableEntity}. */
    @Id
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "routine_id", nullable = false)
    private Routine routine;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @PositiveOrZero
    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Positive
    @Column(name = "target_sets", nullable = false)
    private int targetSets;

    @Positive
    @Column(name = "target_reps", nullable = false)
    private int targetReps;

    @PositiveOrZero
    @Max(3600)
    @Column(name = "rest_seconds", nullable = false)
    private int restSeconds;

    @Positive
    @Column(name = "superset_group")
    private Integer supersetGroup;

    protected RoutineExercise() {
    }

    RoutineExercise(UUID id, Routine routine, Exercise exercise, int orderIndex, int targetSets, int targetReps,
                    int restSeconds, Integer supersetGroup) {
        this.id = id;
        this.routine = routine;
        this.exercise = exercise;
        this.orderIndex = orderIndex;
        this.targetSets = targetSets;
        this.targetReps = targetReps;
        this.restSeconds = restSeconds;
        this.supersetGroup = supersetGroup;
    }

    public UUID getId() {
        return id;
    }

    void apply(Routine.ExerciseSpec spec) {
        this.exercise = spec.exercise();
        this.orderIndex = spec.orderIndex();
        this.targetSets = spec.targetSets();
        this.targetReps = spec.targetReps();
        this.restSeconds = spec.restSeconds();
        this.supersetGroup = spec.supersetGroup();
    }

    public Routine getRoutine() {
        return routine;
    }

    public Exercise getExercise() {
        return exercise;
    }

    public int getOrderIndex() {
        return orderIndex;
    }

    public void setOrderIndex(int orderIndex) {
        this.orderIndex = orderIndex;
    }

    public int getTargetSets() {
        return targetSets;
    }

    public void setTargetSets(int targetSets) {
        this.targetSets = targetSets;
    }

    public int getTargetReps() {
        return targetReps;
    }

    public void setTargetReps(int targetReps) {
        this.targetReps = targetReps;
    }

    public int getRestSeconds() {
        return restSeconds;
    }

    public void setRestSeconds(int restSeconds) {
        this.restSeconds = restSeconds;
    }

    /** Non-null when this exercise is part of a superset/circuit; members share the same value. */
    public Integer getSupersetGroup() {
        return supersetGroup;
    }

    public void setSupersetGroup(Integer supersetGroup) {
        this.supersetGroup = supersetGroup;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RoutineExercise other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
