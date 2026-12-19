package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.workout.Routine;
import com.odyssey.fitnessapp.workout.RoutineRepository;
import com.odyssey.fitnessapp.workout.Split;
import com.odyssey.fitnessapp.workout.SplitRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The only thing the AI connector can write: new routines, alone or as the days of a new split. They
 * are ordinary synced entities, so they reach the phone with the next pull. A new split is never
 * active: switching plans stays the user's decision, made in the app.
 */
@Service
public class PlanWriter {

    public record NewExercise(@NotNull UUID exerciseId, @NotNull @Min(1) @Max(10) Integer sets,
                              @Min(1) @Max(600) Integer repsMin, @NotNull @Min(1) @Max(600) Integer repsMax,
                              @Min(0) @Max(900) Integer restSeconds, @Min(1) @Max(20) Integer supersetGroup) {
    }

    public record NewRoutine(@NotBlank @Size(max = 60) String name,
                             @NotNull @Size(min = 1, max = 20) List<@NotNull @Valid NewExercise> exercises) {
    }

    public record NewSplit(@NotBlank @Size(max = 60) String name,
                           @NotNull @Size(min = 1, max = 7) List<@NotNull @Valid NewRoutine> days) {
    }

    private final RoutineRepository routines;
    private final SplitRepository splits;
    private final ExerciseRepository exercises;
    private final int maxPerDay;

    public PlanWriter(RoutineRepository routines, SplitRepository splits, ExerciseRepository exercises,
                      @Value("${app.connector.max-new-routines-per-day}") int maxPerDay) {
        this.routines = routines;
        this.splits = splits;
        this.exercises = exercises;
        this.maxPerDay = maxPerDay;
    }

    @Transactional
    public UUID createRoutine(User user, NewRoutine plan) {
        checkRoom(user, 1);
        return save(user, plan);
    }

    /** All or nothing: a mistake in one day leaves no half of a split behind. */
    @Transactional
    public UUID createSplit(User user, NewSplit plan) {
        checkRoom(user, plan.days().size());
        List<UUID> days = plan.days().stream().map(day -> save(user, day)).toList();
        Split split = new Split(UUID.randomUUID(), user);
        split.update(plan.name().strip(), null, days, null);
        return splits.saveAndFlush(split).getId();
    }

    private UUID save(User user, NewRoutine plan) {
        List<Routine.ExerciseSpec> specs = new ArrayList<>();
        for (NewExercise e : plan.exercises()) {
            Exercise exercise = exercises.findVisibleExercise(e.exerciseId(), user.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown exercise id " + e.exerciseId()
                            + "; use ids from search_exercises"));
            specs.add(new Routine.ExerciseSpec(null, exercise, specs.size(), e.sets(), e.repsMax(),
                    e.repsMax().equals(e.repsMin()) ? null : e.repsMin(), e.restSeconds(), e.supersetGroup()));
        }
        Routine routine = new Routine(user, plan.name().strip());
        routine.replaceExercises(specs);
        return routines.saveAndFlush(routine).getId();
    }

    private void checkRoom(User user, int adding) {
        if (routines.countByUserIdAndCreatedAtAfter(user.getId(), OffsetDateTime.now().minusDays(1)) + adding > maxPerDay) {
            throw new IllegalArgumentException("Too many new routines today; nothing was created. Try again tomorrow");
        }
    }
}
