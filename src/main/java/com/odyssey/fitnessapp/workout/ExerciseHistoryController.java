package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class ExerciseHistoryController {

    private final ExerciseHistoryService exerciseHistoryService;

    public ExerciseHistoryController(ExerciseHistoryService exerciseHistoryService) {
        this.exerciseHistoryService = exerciseHistoryService;
    }

    /**
     * @param excludeSessionId pass the in-progress session so its own sets don't show up as "last time"
     */
    @GetMapping("/api/exercises/{id}/history")
    public ExerciseHistoryResponse getHistory(@AuthenticationPrincipal UserPrincipal principal,
                                              @PathVariable UUID id,
                                              @RequestParam(required = false) UUID excludeSessionId,
                                              @RequestParam(defaultValue = "10") int limit) {
        return exerciseHistoryService.getHistory(principal.getUser(), id, excludeSessionId, limit);
    }
}
