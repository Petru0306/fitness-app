package com.odyssey.fitnessapp.nutrition;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NutritionGoalRepository extends JpaRepository<NutritionGoal, UUID> {

    List<NutritionGoal> findAllByUserIdOrderByEffectiveFrom(UUID userId);

    Optional<NutritionGoal> findByUserIdAndEffectiveFrom(UUID userId, LocalDate effectiveFrom);
}
