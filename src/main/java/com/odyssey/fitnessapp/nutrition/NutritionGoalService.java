package com.odyssey.fitnessapp.nutrition;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class NutritionGoalService {

    private final NutritionGoalRepository repository;
    private final Clock clock;

    @Autowired
    public NutritionGoalService(NutritionGoalRepository repository) {
        this(repository, Clock.systemUTC());
    }

    NutritionGoalService(NutritionGoalRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<NutritionGoalResponse> goals(UUID userId) {
        return repository.findAllByUserIdOrderByEffectiveFrom(userId).stream().map(NutritionGoalResponse::from).toList();
    }

    /**
     * Sets the goal in force from the user's today. Past days keep their goal; setting it twice on
     * the same day replaces that day's goal.
     */
    public List<NutritionGoalResponse> setGoal(UUID userId, NutritionGoalRequest request) {
        // Every time zone's "today" is within a day of UTC's; anything further is a wrong device date.
        LocalDate utcToday = LocalDate.now(clock);
        if (request.effectiveFrom().isBefore(utcToday.minusDays(1)) || request.effectiveFrom().isAfter(utcToday.plusDays(1))) {
            throw new IllegalArgumentException("effectiveFrom must be today");
        }
        // Targets are set before save(): persist captures the row as it is then (CHECK constraints).
        NutritionGoal goal = repository.findByUserIdAndEffectiveFrom(userId, request.effectiveFrom())
                .orElseGet(() -> new NutritionGoal(userId, request.effectiveFrom()));
        goal.setTargets(request.kcal(), request.proteinG(), request.carbsG(), request.fatG());
        if (goal.getId() == null) {
            repository.save(goal);
        }
        repository.flush();
        return goals(userId);
    }
}
