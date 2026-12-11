package com.odyssey.fitnessapp.exercise;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import com.odyssey.fitnessapp.common.ConflictException;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.sync.SyncEntityType;
import com.odyssey.fitnessapp.sync.TombstoneService;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/exercises")
@Transactional
public class ExerciseController {

    private final ExerciseRepository exerciseRepository;
    private final MuscleGroupRepository muscleGroupRepository;
    private final TombstoneService tombstoneService;

    public ExerciseController(ExerciseRepository exerciseRepository, MuscleGroupRepository muscleGroupRepository,
                              TombstoneService tombstoneService) {
        this.exerciseRepository = exerciseRepository;
        this.muscleGroupRepository = muscleGroupRepository;
        this.tombstoneService = tombstoneService;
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
        Exercise exercise = new Exercise(resolveMuscleGroup(request.muscleGroupId()), request.name(), true);
        exercise.setCreatedByUser(principal.getUser());
        exerciseRepository.save(exercise);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(exercise));
    }

    @PutMapping("/{id}")
    public ExerciseResponse updateExercise(@AuthenticationPrincipal UserPrincipal principal,
                                           @PathVariable UUID id,
                                           @Valid @RequestBody ExerciseRequest request) {
        Exercise exercise = findOwnedCustomExercise(id, principal);
        exercise.setName(request.name());
        exercise.setMuscleGroup(resolveMuscleGroup(request.muscleGroupId()));
        exercise.touch();
        return toResponse(exercise);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteExercise(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        exerciseRepository.delete(findOwnedCustomExercise(id, principal));
        try {
            // flush inside the method so an FK violation surfaces here (and can be reported
            // meaningfully) instead of as a generic failure at commit.
            exerciseRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Exercise is used in routines or workout history and cannot be deleted: " + id);
        }
        tombstoneService.recordNow(principal.getId(), SyncEntityType.EXERCISE, id);
        return ResponseEntity.noContent().build();
    }

    /** Predefined exercises have no owner, so they are never editable or deletable through this lookup. */
    private Exercise findOwnedCustomExercise(UUID id, UserPrincipal principal) {
        return exerciseRepository.findByIdAndCreatedByUserId(id, principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Custom exercise not found: " + id));
    }

    private MuscleGroup resolveMuscleGroup(UUID muscleGroupId) {
        return muscleGroupRepository.findById(muscleGroupId)
                .orElseThrow(() -> new IllegalArgumentException("Muscle group not found: " + muscleGroupId));
    }

    private ExerciseResponse toResponse(Exercise exercise) {
        return new ExerciseResponse(exercise.getId(), exercise.getName(), exercise.getMuscleGroup().getName(), exercise.isCustom(),
                ExerciseContentResponse.of(exercise.getContent()));
    }
}
