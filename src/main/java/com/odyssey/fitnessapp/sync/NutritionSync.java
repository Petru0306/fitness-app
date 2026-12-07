package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.nutrition.BodyWeightEntry;
import com.odyssey.fitnessapp.nutrition.BodyWeightEntryRepository;
import com.odyssey.fitnessapp.nutrition.Food;
import com.odyssey.fitnessapp.nutrition.FoodLogEntry;
import com.odyssey.fitnessapp.nutrition.FoodLogEntryRepository;
import com.odyssey.fitnessapp.nutrition.FoodRepository;
import com.odyssey.fitnessapp.nutrition.Meal;
import com.odyssey.fitnessapp.nutrition.NutritionGoalRepository;
import com.odyssey.fitnessapp.nutrition.Nutrients;
import com.odyssey.fitnessapp.user.User;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.odyssey.fitnessapp.sync.SyncEntityType.BODY_WEIGHT;
import static com.odyssey.fitnessapp.sync.SyncEntityType.FOOD;
import static com.odyssey.fitnessapp.sync.SyncEntityType.FOOD_ENTRY;

/**
 * Push and pull of the nutrition entities (custom foods, food log, body weight). They have no
 * children, so they share one last-write-wins implementation. Called by {@link SyncService},
 * which owns the per-item transactions.
 */
@Component
class NutritionSync {

    /** Days further ahead than this are a wrong device date, not a plan. */
    private static final int MAX_DAYS_AHEAD = 366;

    private final FoodRepository foodRepository;
    private final FoodLogEntryRepository foodLogEntryRepository;
    private final BodyWeightEntryRepository bodyWeightEntryRepository;
    private final NutritionGoalRepository nutritionGoalRepository;
    private final LastWriteWins lww;

    NutritionSync(FoodRepository foodRepository,
                  FoodLogEntryRepository foodLogEntryRepository,
                  BodyWeightEntryRepository bodyWeightEntryRepository,
                  NutritionGoalRepository nutritionGoalRepository,
                  LastWriteWins lww) {
        this.foodRepository = foodRepository;
        this.foodLogEntryRepository = foodLogEntryRepository;
        this.bodyWeightEntryRepository = bodyWeightEntryRepository;
        this.nutritionGoalRepository = nutritionGoalRepository;
        this.lww = lww;
    }

    // ------------------------------------------------------------------ push

    SyncItemResult upsertFood(User user, SyncFood dto) {
        Nutrients nutrients = new Nutrients(dto.kcalPer100g(), dto.proteinPer100g(), dto.carbsPer100g(), dto.fatPer100g());
        return lww.upsert(FOOD, user, dto.id(), dto.modifiedAt(), foodRepository,
                food -> food.isOwnedBy(user.getId()), "Not one of your custom foods",
                () -> Food.custom(dto.id(), user, dto.name(), dto.brand(), nutrients, dto.servingGrams(), dto.servingLabel()),
                food -> food.update(dto.name(), dto.brand(), nutrients, dto.servingGrams(), dto.servingLabel()));
    }

    SyncItemResult upsertFoodEntry(User user, SyncFoodEntry dto) {
        LocalDate day = plausibleDay(dto.loggedOn());
        Nutrients nutrients = new Nutrients(dto.kcalPer100g(), dto.proteinPer100g(), dto.carbsPer100g(), dto.fatPer100g());
        // The entry carries its own copy of the values; a missing or foreign food is just not linked.
        Food food = dto.foodId() == null ? null : foodRepository.findUsable(dto.foodId(), user.getId()).orElse(null);
        return lww.upsert(FOOD_ENTRY, user, dto.id(), dto.modifiedAt(), foodLogEntryRepository,
                entry -> entry.getUser().getId().equals(user.getId()), "Not one of your food entries",
                () -> new FoodLogEntry(dto.id(), user),
                entry -> entry.update(day, Meal.fromDbValue(dto.meal()), food, dto.foodName(), dto.foodBrand(),
                        dto.quantityGrams(), nutrients));
    }

    SyncItemResult upsertBodyWeight(User user, SyncBodyWeight dto) {
        LocalDate day = plausibleDay(dto.measuredOn());
        return lww.upsert(BODY_WEIGHT, user, dto.id(), dto.modifiedAt(), bodyWeightEntryRepository,
                entry -> entry.getUser().getId().equals(user.getId()), "Not one of your body weight entries",
                () -> new BodyWeightEntry(dto.id(), user),
                entry -> entry.update(day, dto.weightKg()));
    }

    SyncItemResult delete(User user, SyncEntityType type, SyncDeletion dto) {
        return switch (type) {
            case FOOD -> lww.delete(FOOD, user, dto, foodRepository, food -> food.isOwnedBy(user.getId()),
                    "Not one of your custom foods");
            case FOOD_ENTRY -> lww.delete(FOOD_ENTRY, user, dto, foodLogEntryRepository,
                    entry -> entry.getUser().getId().equals(user.getId()), "Not one of your food entries");
            case BODY_WEIGHT -> lww.delete(BODY_WEIGHT, user, dto, bodyWeightEntryRepository,
                    entry -> entry.getUser().getId().equals(user.getId()), "Not one of your body weight entries");
            default -> throw new IllegalStateException("Not a nutrition type: " + type);
        };
    }

    static LocalDate plausibleDay(LocalDate day) {
        if (day.isBefore(FoodLogEntry.EARLIEST_DAY) || day.isAfter(LocalDate.now(ZoneOffset.UTC).plusDays(MAX_DAYS_AHEAD))) {
            throw new IllegalArgumentException("Implausible date: " + day);
        }
        return day;
    }

    // ------------------------------------------------------------------ pull

    List<SyncFood> customFoodsChangedSince(UUID userId, OffsetDateTime since) {
        return foodRepository.findCustomChangedSince(userId, since).stream()
                .map(f -> new SyncFood(f.getId(), f.getName(), f.getBrand(), f.getNutrients().kcal(),
                        f.getNutrients().protein(), f.getNutrients().carbs(), f.getNutrients().fat(),
                        f.getServingGrams(), f.getServingLabel(), f.getModifiedAt()))
                .toList();
    }

    List<SyncFoodEntry> foodEntriesChangedSince(UUID userId, OffsetDateTime since) {
        return foodLogEntryRepository.findChangedSince(userId, since).stream()
                .map(e -> new SyncFoodEntry(e.getId(), e.getLoggedOn(), e.getMeal().toDbValue(),
                        e.getFood() == null ? null : e.getFood().getId(), e.getFoodName(), e.getFoodBrand(),
                        e.getQuantityGrams(), e.getNutrients().kcal(), e.getNutrients().protein(),
                        e.getNutrients().carbs(), e.getNutrients().fat(), e.getModifiedAt()))
                .toList();
    }

    List<SyncBodyWeight> bodyWeightsChangedSince(UUID userId, OffsetDateTime since) {
        return bodyWeightEntryRepository.findChangedSince(userId, since).stream()
                .map(e -> new SyncBodyWeight(e.getId(), e.getMeasuredOn(), e.getWeightKg(), e.getModifiedAt()))
                .toList();
    }

    List<SyncNutritionGoal> goals(UUID userId) {
        return nutritionGoalRepository.findAllByUserIdOrderByEffectiveFrom(userId).stream()
                .map(g -> new SyncNutritionGoal(g.getEffectiveFrom(), g.getKcal(), g.getProteinGrams(),
                        g.getCarbsGrams(), g.getFatGrams()))
                .toList();
    }
}
