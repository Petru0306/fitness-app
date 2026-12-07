package com.odyssey.fitnessapp.nutrition;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/** Daily calorie and macro targets in force from {@code effectiveFrom} until the next goal. */
@Entity
@Table(name = "nutrition_goals")
public class NutritionGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @Column(nullable = false)
    private int kcal;

    @Column(name = "protein_g", nullable = false)
    private int proteinGrams;

    @Column(name = "carbs_g", nullable = false)
    private int carbsGrams;

    @Column(name = "fat_g", nullable = false)
    private int fatGrams;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected NutritionGoal() {
    }

    public NutritionGoal(UUID userId, LocalDate effectiveFrom) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.effectiveFrom = Objects.requireNonNull(effectiveFrom, "effectiveFrom");
    }

    public void setTargets(int kcal, int proteinGrams, int carbsGrams, int fatGrams) {
        this.kcal = kcal;
        this.proteinGrams = proteinGrams;
        this.carbsGrams = carbsGrams;
        this.fatGrams = fatGrams;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public int getKcal() {
        return kcal;
    }

    public int getProteinGrams() {
        return proteinGrams;
    }

    public int getCarbsGrams() {
        return carbsGrams;
    }

    public int getFatGrams() {
        return fatGrams;
    }
}
