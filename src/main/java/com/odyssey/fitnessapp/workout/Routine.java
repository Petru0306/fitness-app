package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
public class Routine {

    public static final int DEFAULT_REST_SECONDS = 90;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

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
        this.user = user;
        this.name = name;
    }

    public RoutineExercise addExercise(Exercise exercise, int orderIndex, int targetSets, int targetReps) {
        return addExercise(new ExerciseSpec(exercise, orderIndex, targetSets, targetReps, DEFAULT_REST_SECONDS, null));
    }

    /**
     * Adds a single exercise. Superset invariants span several rows, so they are checked by
     * {@link #replaceExercises}, which is the path the API uses; callers building a superset
     * through this method are responsible for keeping its members adjacent.
     */
    public RoutineExercise addExercise(ExerciseSpec spec) {
        RoutineExercise routineExercise = new RoutineExercise(this, spec.exercise(), spec.orderIndex(),
                spec.targetSets(), spec.targetReps(), spec.restSeconds(), spec.supersetGroup());
        routineExercises.add(routineExercise);
        return routineExercise;
    }

    public void removeExercise(RoutineExercise routineExercise) {
        routineExercises.remove(routineExercise);
    }

    public void replaceExercises(List<ExerciseSpec> specs) {
        validate(specs);
        routineExercises.clear();
        for (ExerciseSpec spec : specs) {
            addExercise(spec);
        }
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

    public record ExerciseSpec(Exercise exercise, int orderIndex, int targetSets, int targetReps,
                               int restSeconds, Integer supersetGroup) {
        public ExerciseSpec {
            Objects.requireNonNull(exercise, "exercise");
        }
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
