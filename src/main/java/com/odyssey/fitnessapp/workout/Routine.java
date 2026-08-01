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
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "routines")
public class Routine {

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
        RoutineExercise routineExercise = new RoutineExercise(this, exercise, orderIndex, targetSets, targetReps);
        routineExercises.add(routineExercise);
        return routineExercise;
    }

    public void removeExercise(RoutineExercise routineExercise) {
        routineExercises.remove(routineExercise);
    }

    public void replaceExercises(List<ExerciseSpec> specs) {
        routineExercises.clear();
        for (ExerciseSpec spec : specs) {
            addExercise(spec.exercise(), spec.orderIndex(), spec.targetSets(), spec.targetReps());
        }
    }

    public record ExerciseSpec(Exercise exercise, int orderIndex, int targetSets, int targetReps) {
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
