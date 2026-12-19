package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "workout_sessions")
public class WorkoutSession extends SyncableEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "routine_id")
    private Routine routine;

    /** Set by the server for REST-started sessions, or by the device that started it offline. */
    @NotNull
    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Column(name = "ended_at")
    private OffsetDateTime endedAt;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutSet> workoutSets = new ArrayList<>();

    protected WorkoutSession() {
    }

    public WorkoutSession(User user, Routine routine) {
        this(UUID.randomUUID(), user, routine, OffsetDateTime.now());
    }

    public WorkoutSession(UUID id, User user, Routine routine, OffsetDateTime startedAt) {
        super(id);
        this.user = user;
        this.routine = routine;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
    }

    public WorkoutSet addSet(Exercise exercise, int setNumber, BigDecimal weight, int reps, boolean isWarmup) {
        return addSet(exercise, setNumber, weight, reps, isWarmup, null);
    }

    /** {@code rir}: reps in reserve, null when not given. */
    public WorkoutSet addSet(Exercise exercise, int setNumber, BigDecimal weight, int reps, boolean isWarmup, Integer rir) {
        return addSet(new SetSpec(UUID.randomUUID(), exercise, setNumber, weight, reps, isWarmup, rir));
    }

    private WorkoutSet addSet(SetSpec spec) {
        WorkoutSet workoutSet = new WorkoutSet(spec.id(), this, spec.exercise(), spec.setNumber(), spec.weightKg(),
                spec.reps(), spec.warmup(), spec.rir());
        workoutSets.add(workoutSet);
        touch();
        return workoutSet;
    }

    public void removeSet(WorkoutSet workoutSet) {
        workoutSets.remove(workoutSet);
        touch();
    }

    /**
     * Makes the set list match {@code specs}, matching sets by id: existing sets are updated in
     * place, missing ones removed, unknown ids added. Returns the removed sets, so callers can
     * release records that point at them before the flush deletes them.
     */
    public List<WorkoutSet> syncSets(List<SetSpec> specs) {
        Map<UUID, SetSpec> specsById = new HashMap<>();
        for (SetSpec spec : specs) {
            if (specsById.put(spec.id(), spec) != null) {
                throw new IllegalArgumentException("Duplicate set id: " + spec.id());
            }
        }

        List<WorkoutSet> removed = workoutSets.stream().filter(s -> !specsById.containsKey(s.getId())).toList();
        workoutSets.removeAll(removed);

        Map<UUID, WorkoutSet> existingById = new HashMap<>();
        workoutSets.forEach(s -> existingById.put(s.getId(), s));
        for (SetSpec spec : specs) {
            WorkoutSet existing = existingById.get(spec.id());
            if (existing == null) {
                addSet(spec);
            } else {
                existing.apply(spec);
            }
        }
        touch();
        return removed;
    }

    /** A set as described by a client; weight in kg, {@code rir} null when not given. */
    public record SetSpec(UUID id, Exercise exercise, int setNumber, BigDecimal weightKg, int reps, boolean warmup,
                          Integer rir) {
        public SetSpec {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(exercise, "exercise");
            Objects.requireNonNull(weightKg, "weightKg");
        }
    }

    public void endSession() {
        this.endedAt = OffsetDateTime.now();
        touch();
    }

    public void setRoutine(Routine routine) {
        this.routine = routine;
    }

    public void setStartedAt(OffsetDateTime startedAt) {
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
    }

    public void setEndedAt(OffsetDateTime endedAt) {
        this.endedAt = endedAt;
    }

    public User getUser() {
        return user;
    }

    public Routine getRoutine() {
        return routine;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public OffsetDateTime getEndedAt() {
        return endedAt;
    }

    public List<WorkoutSet> getWorkoutSets() {
        return Collections.unmodifiableList(workoutSets);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorkoutSession other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
