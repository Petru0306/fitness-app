package com.odyssey.fitnessapp.nutrition;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Calorie/macro goals: set online (like the weight unit); every sync pull carries the full list. */
@RestController
@RequestMapping("/api/nutrition/goals")
public class NutritionGoalController {

    private final NutritionGoalService service;

    public NutritionGoalController(NutritionGoalService service) {
        this.service = service;
    }

    @GetMapping
    public List<NutritionGoalResponse> goals(@AuthenticationPrincipal UserPrincipal principal) {
        return service.goals(principal.getId());
    }

    /** Returns the whole goal history after the change. */
    @PutMapping
    public List<NutritionGoalResponse> setGoal(@AuthenticationPrincipal UserPrincipal principal,
                                               @Valid @RequestBody NutritionGoalRequest request) {
        return service.setGoal(principal.getId(), request);
    }
}
