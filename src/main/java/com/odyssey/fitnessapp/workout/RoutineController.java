package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import com.odyssey.fitnessapp.common.ResourceNotFoundException;
import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.sync.SyncEntityType;
import com.odyssey.fitnessapp.sync.TombstoneService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/routines")
@Transactional
public class RoutineController {

    private final RoutineRepository routineRepository;
    private final ExerciseRepository exerciseRepository;
    private final ProgressionService progressionService;
    private final TombstoneService tombstoneService;

    public RoutineController(RoutineRepository routineRepository, ExerciseRepository exerciseRepository,
                             ProgressionService progressionService, TombstoneService tombstoneService) {
        this.routineRepository = routineRepository;
        this.exerciseRepository = exerciseRepository;
        this.progressionService = progressionService;
        this.tombstoneService = tombstoneService;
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
        routine.replaceExercises(toSpecs(request, principal));
        // saveAndFlush, not save: @CreationTimestamp is only populated on the in-memory
        // entity once the INSERT actually runs, which a plain save() defers until commit.
        routineRepository.saveAndFlush(routine);

        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(routine));
    }

    @GetMapping("/{id}")
    public RoutineResponse getRoutine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return toResponse(findOwnedRoutine(id, principal));
    }

    /**
     * Progressive overload targets for each exercise of the routine, based on the last time it was performed.
     *
     * @param excludeSessionId pass the in-progress session so its own sets don't count as "last time"
     */
    @GetMapping("/{id}/suggestions")
    @Transactional(readOnly = true)
    public List<ProgressionSuggestionResponse> getSuggestions(@AuthenticationPrincipal UserPrincipal principal,
                                                              @PathVariable UUID id,
                                                              @RequestParam(required = false) UUID excludeSessionId) {
        return progressionService.suggestForRoutine(id, principal.getUser(), excludeSessionId);
    }

    @PutMapping("/{id}")
    public RoutineResponse updateRoutine(@AuthenticationPrincipal UserPrincipal principal,
                                          @PathVariable UUID id,
                                          @Valid @RequestBody RoutineRequest request) {
        Routine routine = findOwnedRoutine(id, principal);
        routine.setName(request.name());

        routine.replaceExercises(toSpecs(request, principal));

        // flush(), never save()/saveAndFlush() here: the routine is already managed, and save()
        // would merge() it, copying the new RoutineExercise children instead of persisting them
        // (see CLAUDE.md). Flushing also makes the deferred order_index check run now, not at commit.
        routineRepository.flush();

        return toResponse(routine);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRoutine(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        routineRepository.delete(findOwnedRoutine(id, principal));
        tombstoneService.recordNow(principal.getId(), SyncEntityType.ROUTINE, id);
        return ResponseEntity.noContent().build();
    }

    private Routine findOwnedRoutine(UUID id, UserPrincipal principal) {
        return routineRepository.findByIdAndUserId(id, principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Routine not found: " + id));
    }

    private List<Routine.ExerciseSpec> toSpecs(RoutineRequest request, UserPrincipal principal) {
        return request.exercises().stream()
                .map(er -> new Routine.ExerciseSpec(null, resolveExercise(er.exerciseId(), principal), er.orderIndex(),
                        er.targetSets(), er.targetReps(), er.targetRepsMin(), er.restSeconds(), er.supersetGroup()))
                .toList();
    }

    private Exercise resolveExercise(UUID exerciseId, UserPrincipal principal) {
        return exerciseRepository.findVisibleExercise(exerciseId, principal.getId())
                .orElseThrow(() -> new IllegalArgumentException("Exercise not found: " + exerciseId));
    }

    private RoutineResponse toResponse(Routine routine) {
        List<RoutineExerciseResponse> exercises = routine.getRoutineExercises().stream()
                .map(re -> new RoutineExerciseResponse(re.getId(), re.getExercise().getId(), re.getExercise().getName(),
                        re.getOrderIndex(), re.getTargetSets(), re.getTargetReps(), re.getTargetRepsMin(), re.getRestSeconds(),
                        re.getSupersetGroup()))
                .toList();
        return new RoutineResponse(routine.getId(), routine.getName(), exercises, routine.getCreatedAt());
    }
}
