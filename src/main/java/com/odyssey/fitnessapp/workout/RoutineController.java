package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import jakarta.validation.Valid;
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
@RequestMapping("/api/routines")
@Transactional
public class RoutineController {

    private final RoutineRepository routineRepository;
    private final ExerciseRepository exerciseRepository;

    public RoutineController(RoutineRepository routineRepository, ExerciseRepository exerciseRepository) {
        this.routineRepository = routineRepository;
        this.exerciseRepository = exerciseRepository;
    }

    @GetMapping
    public List<RoutineResponse> listRoutines(@AuthenticationPrincipal UserPrincipal principal) {
        return routineRepository.findAllByUserId(principal.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping
    public ResponseEntity<RoutineResponse> createRoutine(@AuthenticationPrincipal UserPrincipal principal,
                                                           @Valid @RequestBody RoutineRequest request) {
        Routine routine = new Routine(principal.getUser(), request.name());
        for (RoutineExerciseRequest exerciseRequest : request.exercises()) {
            Exercise exercise = resolveExercise(exerciseRequest.exerciseId(), principal);
            routine.addExercise(exercise, exerciseRequest.orderIndex(), exerciseRequest.targetSets(), exerciseRequest.targetReps());
        }
        // saveAndFlush, not save: @CreationTimestamp is only populated on the in-memory
        // entity once the INSERT actually runs, which a plain save() defers until commit.
        routineRepository.saveAndFlush(routine);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(routine));
    }

    @GetMapping("/{id}")
    public RoutineResponse getRoutine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return toResponse(findOwnedRoutine(id, principal));
    }

    @PutMapping("/{id}")
    public RoutineResponse updateRoutine(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID id,
                                          @Valid @RequestBody RoutineRequest request) {
        Routine routine = findOwnedRoutine(id, principal);
        routine.setName(request.name());

        List<Routine.ExerciseSpec> specs = request.exercises().stream()
                .map(er -> new Routine.ExerciseSpec(resolveExercise(er.exerciseId(), principal), er.orderIndex(), er.targetSets(), er.targetReps()))
                .toList();
        routine.replaceExercises(specs);

        // flush, not just rely on commit-time dirty-checking: the new RoutineExercise
        // rows need their generated ids populated before we read them for the response.
        routineRepository.saveAndFlush(routine);

        return toResponse(routine);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRoutine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        routineRepository.delete(findOwnedRoutine(id, principal));
        return ResponseEntity.noContent().build();
    }

    private Routine findOwnedRoutine(UUID id, UserPrincipal principal) {
        return routineRepository.findByIdAndUserId(id, principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Routine not found: " + id));
    }

    private Exercise resolveExercise(UUID exerciseId, UserPrincipal principal) {
        return exerciseRepository.findVisibleExercise(exerciseId, principal.getId())
                .orElseThrow(() -> new IllegalArgumentException("Exercise not found: " + exerciseId));
    }

    private RoutineResponse toResponse(Routine routine) {
        List<RoutineExerciseResponse> exercises = routine.getRoutineExercises().stream()
                .map(re -> new RoutineExerciseResponse(re.getId(), re.getExercise().getId(), re.getExercise().getName(),
                        re.getOrderIndex(), re.getTargetSets(), re.getTargetReps()))
                .toList();
        return new RoutineResponse(routine.getId(), routine.getName(), exercises, routine.getCreatedAt());
    }
}
