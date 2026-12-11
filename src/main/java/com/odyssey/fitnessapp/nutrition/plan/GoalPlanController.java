package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Daily-targets questionnaire: POST the answers, get proposed calories and macros back. Nothing
 * is saved; the phone applies the targets with PUT /api/nutrition/goals once the user accepts.
 */
@RestController
@RequestMapping("/api/nutrition/goals/plan")
public class GoalPlanController {

    private final GoalPlanService service;

    public GoalPlanController(GoalPlanService service) {
        this.service = service;
    }

    @GetMapping
    public GoalPlanService.Status status(@AuthenticationPrincipal UserPrincipal principal) {
        return service.status(principal.getId());
    }

    @PostMapping
    public GoalPlanResponse plan(@AuthenticationPrincipal UserPrincipal principal,
                                 @Valid @RequestBody GoalQuestionnaire answers) {
        return service.plan(principal.getId(), answers);
    }
}
