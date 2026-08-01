package com.odyssey.fitnessapp.exercise;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/exercises")
@Transactional
public class ExerciseController {

    private final ExerciseRepository exerciseRepository;
    private final MuscleGroupRepository muscleGroupRepository;

    public ExerciseController(ExerciseRepository exerciseRepository, MuscleGroupRepository muscleGroupRepository) {
        this.exerciseRepository = exerciseRepository;
        this.muscleGroupRepository = muscleGroupRepository;
    }

    @GetMapping
    public List<ExerciseResponse> listExercises(@AuthenticationPrincipal UserPrincipal principal) {
        return exerciseRepository.findByCreatedByUserIsNullOrCreatedByUserId(principal.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    public ResponseEntity<ExerciseResponse> createExercise(@AuthenticationPrincipal UserPrincipal principal,
                                                             @Valid @RequestBody ExerciseRequest request) {
        MuscleGroup muscleGroup = muscleGroupRepository.findById(request.muscleGroupId())
                .orElseThrow(() -> new IllegalArgumentException("Muscle group not found: " + request.muscleGroupId()));

        Exercise exercise = new Exercise(muscleGroup, request.name(), true);
        exercise.setCreatedByUser(principal.getUser());
        exerciseRepository.save(exercise);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(exercise));
    }

    private ExerciseResponse toResponse(Exercise exercise) {
        return new ExerciseResponse(exercise.getId(), exercise.getName(), exercise.getMuscleGroup().getName(), exercise.isCustom());
    }
}
