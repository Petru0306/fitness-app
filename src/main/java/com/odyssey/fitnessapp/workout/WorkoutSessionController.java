package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/workout-sessions")
public class WorkoutSessionController {

    private final WorkoutSessionService workoutSessionService;

    public WorkoutSessionController(WorkoutSessionService workoutSessionService) {
        this.workoutSessionService = workoutSessionService;
    }

    @PostMapping
    public ResponseEntity<WorkoutSessionResponse> startSession(@AuthenticationPrincipal UserPrincipal principal,
                                                                 @RequestBody StartSessionRequest request) {
        WorkoutSession session = workoutSessionService.startSession(principal.getUser(), request.routineId());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(session));
    }

    @GetMapping
    public List<WorkoutSessionResponse> listSessions(@AuthenticationPrincipal UserPrincipal principal) {
        return workoutSessionService.listSessions(principal.getUser()).stream()
                .map(this::toResponse)
                .toList();
    }

    @GetMapping("/{id}")
    public WorkoutSessionResponse getSession(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return toResponse(workoutSessionService.getSession(id, principal.getUser()));
    }

    @PostMapping("/{id}/sets")
    public ResponseEntity<WorkoutSetResponse> logSet(@AuthenticationPrincipal UserPrincipal principal,
                                                       @PathVariable UUID id,
                                                       @Valid @RequestBody LogSetRequest request) {
        WorkoutSet set = workoutSessionService.logSet(id, principal.getUser(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(set));
    }

    @DeleteMapping("/{id}/sets/{setId}")
    public ResponseEntity<Void> removeSet(@AuthenticationPrincipal UserPrincipal principal,
                                           @PathVariable UUID id,
                                           @PathVariable UUID setId) {
        workoutSessionService.removeSet(id, setId, principal.getUser());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/end")
    public WorkoutSessionResponse endSession(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        return toResponse(workoutSessionService.endSession(id, principal.getUser()));
    }

    private WorkoutSessionResponse toResponse(WorkoutSession session) {
        List<WorkoutSetResponse> sets = session.getWorkoutSets().stream()
                .map(this::toResponse)
                .toList();
        Routine routine = session.getRoutine();
        return new WorkoutSessionResponse(session.getId(), routine == null ? null : routine.getId(),
                routine == null ? null : routine.getName(), session.getStartedAt(), session.getEndedAt(), sets);
    }

    private WorkoutSetResponse toResponse(WorkoutSet set) {
        return new WorkoutSetResponse(set.getId(), set.getExercise().getId(), set.getExercise().getName(),
                set.getSetNumber(), set.getWeight(), set.getReps(), set.isWarmup());
    }
}
