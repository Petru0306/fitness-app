package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "workout_sets")
public class WorkoutSet {

    /** Assigned (client-generated when synced), see {@link com.odyssey.fitnessapp.common.SyncableEntity}. */
    @Id
    private UUID id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private WorkoutSession session;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exercise_id", nullable = false)
    private Exercise exercise;

    @Positive
    @Column(name = "set_number", nullable = false)
    private int setNumber;

    @NotNull
    @PositiveOrZero
    @Column(nullable = false, precision = 7, scale = 3)
    private BigDecimal weight;

    @Positive
    @Column(nullable = false)
    private int reps;

    @Column(name = "is_warmup", nullable = false)
    private boolean warmup;

    /** Reps in reserve as felt by the user, 0-6 (6 = six or more); null when not given. */
    private Integer rir;

    protected WorkoutSet() {
    }

    WorkoutSet(UUID id, WorkoutSession session, Exercise exercise, int setNumber, BigDecimal weight, int reps,
               boolean warmup, Integer rir) {
        this.id = id;
        this.session = session;
        this.exercise = exercise;
        this.setNumber = setNumber;
        this.weight = weight;
        this.reps = reps;
        this.warmup = warmup;
        this.rir = rir;
    }

    public UUID getId() {
        return id;
    }

    void apply(WorkoutSession.SetSpec spec) {
        this.exercise = spec.exercise();
        this.setNumber = spec.setNumber();
        this.weight = spec.weightKg();
        this.reps = spec.reps();
        this.warmup = spec.warmup();
        this.rir = spec.rir();
    }

    public WorkoutSession getSession() {
        return session;
    }

    public Exercise getExercise() {
        return exercise;
    }

    public int getSetNumber() {
        return setNumber;
    }

    public void setSetNumber(int setNumber) {
        this.setNumber = setNumber;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }

    public int getReps() {
        return reps;
    }

    public void setReps(int reps) {
        this.reps = reps;
    }

    public boolean isWarmup() {
        return warmup;
    }

    public void setWarmup(boolean warmup) {
        this.warmup = warmup;
    }

    public Integer getRir() {
        return rir;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorkoutSet other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
