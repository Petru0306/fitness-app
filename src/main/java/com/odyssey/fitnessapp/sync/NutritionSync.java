package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.common.SyncableEntity;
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
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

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
    private final TombstoneService tombstoneService;

    NutritionSync(FoodRepository foodRepository,
                  FoodLogEntryRepository foodLogEntryRepository,
                  BodyWeightEntryRepository bodyWeightEntryRepository,
                  NutritionGoalRepository nutritionGoalRepository,
                  TombstoneService tombstoneService) {
        this.foodRepository = foodRepository;
        this.foodLogEntryRepository = foodLogEntryRepository;
        this.bodyWeightEntryRepository = bodyWeightEntryRepository;
        this.nutritionGoalRepository = nutritionGoalRepository;
        this.tombstoneService = tombstoneService;
    }

    // ------------------------------------------------------------------ push

    SyncItemResult upsertFood(User user, SyncFood dto) {
        Nutrients nutrients = new Nutrients(dto.kcalPer100g(), dto.proteinPer100g(), dto.carbsPer100g(), dto.fatPer100g());
        return upsert(FOOD, user, dto.id(), dto.modifiedAt(), foodRepository,
                food -> food.isOwnedBy(user.getId()), "Not one of your custom foods",
                () -> Food.custom(dto.id(), user, dto.name(), dto.brand(), nutrients, dto.servingGrams(), dto.servingLabel()),
                food -> food.update(dto.name(), dto.brand(), nutrients, dto.servingGrams(), dto.servingLabel()));
    }

    SyncItemResult upsertFoodEntry(User user, SyncFoodEntry dto) {
        LocalDate day = plausibleDay(dto.loggedOn());
        Nutrients nutrients = new Nutrients(dto.kcalPer100g(), dto.proteinPer100g(), dto.carbsPer100g(), dto.fatPer100g());
        // The entry carries its own copy of the values; a missing or foreign food is just not linked.
        Food food = dto.foodId() == null ? null : foodRepository.findUsable(dto.foodId(), user.getId()).orElse(null);
        return upsert(FOOD_ENTRY, user, dto.id(), dto.modifiedAt(), foodLogEntryRepository,
                entry -> entry.getUser().getId().equals(user.getId()), "Not one of your food entries",
                () -> new FoodLogEntry(dto.id(), user),
                entry -> entry.update(day, Meal.fromDbValue(dto.meal()), food, dto.foodName(), dto.foodBrand(),
                        dto.quantityGrams(), nutrients));
    }

    SyncItemResult upsertBodyWeight(User user, SyncBodyWeight dto) {
        LocalDate day = plausibleDay(dto.measuredOn());
        return upsert(BODY_WEIGHT, user, dto.id(), dto.modifiedAt(), bodyWeightEntryRepository,
                entry -> entry.getUser().getId().equals(user.getId()), "Not one of your body weight entries",
                () -> new BodyWeightEntry(dto.id(), user),
                entry -> entry.update(day, dto.weightKg()));
    }

    SyncItemResult delete(User user, SyncEntityType type, SyncDeletion dto) {
        return switch (type) {
            case FOOD -> delete(FOOD, user, dto, foodRepository, food -> food.isOwnedBy(user.getId()),
                    "Not one of your custom foods");
            case FOOD_ENTRY -> delete(FOOD_ENTRY, user, dto, foodLogEntryRepository,
                    entry -> entry.getUser().getId().equals(user.getId()), "Not one of your food entries");
            case BODY_WEIGHT -> delete(BODY_WEIGHT, user, dto, bodyWeightEntryRepository,
                    entry -> entry.getUser().getId().equals(user.getId()), "Not one of your body weight entries");
            default -> throw new IllegalStateException("Not a nutrition type: " + type);
        };
    }

    /**
     * Last-write-wins upsert of a childless entity owned by one user: an older change than the
     * stored one, or than the entity's deletion, is STALE; an equal one is a re-send (APPLIED).
     */
    private <E extends SyncableEntity> SyncItemResult upsert(SyncEntityType type, User user, UUID id,
                                                             OffsetDateTime clientModifiedAt,
                                                             JpaRepository<E, UUID> repository,
                                                             Predicate<E> isOwn, String notOwnMessage,
                                                             Supplier<E> create, Consumer<E> apply) {
        OffsetDateTime modifiedAt = SyncService.clientTime(clientModifiedAt);
        Optional<E> existing = repository.findById(id);
        Optional<OffsetDateTime> deletedAt = Optional.empty();
        if (existing.isPresent()) {
            if (!isOwn.test(existing.get())) {
                return SyncItemResult.rejected(type, id, notOwnMessage);
            }
            if (!modifiedAt.isAfter(existing.get().getModifiedAt())) {
                return SyncService.notNewer(type, existing.get(), modifiedAt);
            }
        } else {
            deletedAt = tombstoneService.deletedAt(user.getId(), type, id);
            if (deletedAt.isPresent() && !modifiedAt.isAfter(deletedAt.get())) {
                tombstoneService.requestResend(user.getId(), type, id);
                return SyncItemResult.stale(type, id, "Deleted after this change");
            }
        }

        E entity = existing.orElseGet(create);
        apply.accept(entity);
        entity.markModified(modifiedAt);
        if (existing.isEmpty()) {
            repository.save(entity);
        }
        // Surfaces id clashes / constraint violations as this item's failure, translated.
        repository.flush();
        deletedAt.ifPresent(at -> tombstoneService.clear(user.getId(), type, id));
        return SyncItemResult.applied(type, id);
    }

    private <E extends SyncableEntity> SyncItemResult delete(SyncEntityType type, User user, SyncDeletion dto,
                                                             JpaRepository<E, UUID> repository,
                                                             Predicate<E> isOwn, String notOwnMessage) {
        OffsetDateTime deletedAt = SyncService.clientTime(dto.deletedAt());
        Optional<E> existing = repository.findById(dto.id());
        if (existing.isPresent()) {
            E entity = existing.get();
            if (!isOwn.test(entity)) {
                return SyncItemResult.rejected(type, dto.id(), notOwnMessage);
            }
            if (entity.getModifiedAt().isAfter(deletedAt)) {
                entity.requestResend();
                return SyncItemResult.stale(type, dto.id(), "Changed after this deletion");
            }
            repository.delete(entity);
            repository.flush();
        }
        tombstoneService.record(user.getId(), type, dto.id(), deletedAt);
        return SyncItemResult.applied(type, dto.id());
    }

    private static LocalDate plausibleDay(LocalDate day) {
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
