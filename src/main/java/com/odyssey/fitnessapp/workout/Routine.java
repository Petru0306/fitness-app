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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "routines")
public class Routine extends SyncableEntity {


    @NotNull
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @NotBlank
    @Size(max = 255)
    @Column(nullable = false)
    private String name;

    @OneToMany(mappedBy = "routine", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<RoutineExercise> routineExercises = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Routine() {
    }

    public Routine(User user, String name) {
        this(UUID.randomUUID(), user, name);
    }

    public Routine(UUID id, User user, String name) {
        super(id);
        this.user = user;
        this.name = name;
    }

    public RoutineExercise addExercise(Exercise exercise, int orderIndex, int targetSets, int targetReps) {
        return addExercise(new ExerciseSpec(null, exercise, orderIndex, targetSets, targetReps, null, null, null));
    }

    /**
     * Adds a single exercise. Superset invariants span several rows, so they are checked by
     * {@link #replaceExercises}, which is the path the API uses; callers building a superset
     * through this method are responsible for keeping its members adjacent.
     */
    public RoutineExercise addExercise(ExerciseSpec spec) {
        RoutineExercise routineExercise = new RoutineExercise(
                spec.id() == null ? UUID.randomUUID() : spec.id(), this, spec.exercise(), spec.orderIndex(),
                spec.targetSets(), spec.targetReps(), spec.targetRepsMin(), spec.restSeconds(), spec.supersetGroup());
        routineExercises.add(routineExercise);
        touch();
        return routineExercise;
    }

    public void removeExercise(RoutineExercise routineExercise) {
        routineExercises.remove(routineExercise);
        touch();
    }

    /** Replaces the whole exercise list with new rows (REST API: the client sends no child ids). */
    public void replaceExercises(List<ExerciseSpec> specs) {
        validate(specs);
        routineExercises.clear();
        for (ExerciseSpec spec : specs) {
            addExercise(spec);
        }
        touch();
    }

    /**
     * Makes the exercise list match {@code specs}, matching rows by id: existing rows are updated
     * in place, missing ones removed, unknown ids added (sync: child ids come from the client, so
     * a delete + re-insert of the same id within one flush must be avoided).
     */
    public void syncExercises(List<ExerciseSpec> specs) {
        validate(specs);
        Map<UUID, ExerciseSpec> specsById = new HashMap<>();
        for (ExerciseSpec spec : specs) {
            if (spec.id() == null || specsById.put(spec.id(), spec) != null) {
                throw new IllegalArgumentException("Routine exercise ids must be present and unique");
            }
        }

        routineExercises.removeIf(existing -> !specsById.containsKey(existing.getId()));
        Map<UUID, RoutineExercise> existingById = new HashMap<>();
        routineExercises.forEach(re -> existingById.put(re.getId(), re));

        for (ExerciseSpec spec : specs) {
            RoutineExercise existing = existingById.get(spec.id());
            if (existing == null) {
                addExercise(spec);
            } else {
                existing.apply(spec);
            }
        }
        touch();
    }

    /**
     * Order indexes must be unique, and every superset group must have at least two members that
     * sit next to each other in the routine's order (a superset is performed back-to-back, so it
     * cannot be interrupted by an unrelated exercise).
     */
    static void validate(List<ExerciseSpec> specs) {
        Set<Integer> orderIndexes = new HashSet<>();
        for (ExerciseSpec spec : specs) {
            if (!orderIndexes.add(spec.orderIndex())) {
                throw new IllegalArgumentException("Duplicate orderIndex: " + spec.orderIndex());
            }
            Integer min = spec.targetRepsMin();
            if (min != null && (min < 1 || min > spec.targetReps())) {
                throw new IllegalArgumentException("Rep range " + min + "-" + spec.targetReps() + " is invalid");
            }
        }

        List<ExerciseSpec> ordered = specs.stream()
                .sorted(Comparator.comparingInt(ExerciseSpec::orderIndex))
                .toList();

        Map<Integer, Integer> groupSizes = new HashMap<>();
        Set<Integer> closedGroups = new HashSet<>();
        Integer previousGroup = null;
        for (ExerciseSpec spec : ordered) {
            Integer group = spec.supersetGroup();
            if (previousGroup != null && !previousGroup.equals(group)) {
                closedGroups.add(previousGroup);
            }
            if (group != null) {
                if (closedGroups.contains(group)) {
                    throw new IllegalArgumentException(
                            "Superset group " + group + " must contain adjacent exercises (by orderIndex)");
                }
                groupSizes.merge(group, 1, Integer::sum);
            }
            previousGroup = group;
        }

        groupSizes.forEach((group, size) -> {
            if (size < 2) {
                throw new IllegalArgumentException("Superset group " + group + " must contain at least 2 exercises");
            }
        });
    }

    /**
     * {@code id} is the routine exercise's own id: null for a new row created by the server.
     * {@code targetRepsMin}: bottom of the rep range (null = single target); {@code restSeconds}:
     * null = automatic rest.
     */
    public record ExerciseSpec(UUID id, Exercise exercise, int orderIndex, int targetSets, int targetReps,
                               Integer targetRepsMin, Integer restSeconds, Integer supersetGroup) {
        public ExerciseSpec {
            Objects.requireNonNull(exercise, "exercise");
        }
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        touch();
    }

    public List<RoutineExercise> getRoutineExercises() {
        return Collections.unmodifiableList(routineExercises);
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Routine other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
