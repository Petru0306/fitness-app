package com.odyssey.fitnessapp.sync;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.nutrition.NutritionGoalRequest;
import com.odyssey.fitnessapp.nutrition.NutritionGoalService;
import com.odyssey.fitnessapp.sync.SyncItemResult.Status;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sync of custom foods, the food log, body weight and goals, against the real database. */
@SpringBootTest
class NutritionSyncIntegrationTest {

    @Autowired private SyncService syncService;
    @Autowired private NutritionGoalService goalService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID> userIds = new ArrayList<>();
    private final List<String> offBarcodes = new ArrayList<>();
    private User user;
    private OffsetDateTime t0;
    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        user = newUser();
        t0 = OffsetDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MICROS);
    }

    @AfterEach
    void tearDown() {
        for (UUID id : userIds) {
            jdbc.update("DELETE FROM users WHERE id = ?", id); // nutrition rows cascade
        }
        for (String barcode : offBarcodes) {
            jdbc.update("DELETE FROM foods WHERE source = 'off' AND barcode = ?", barcode);
        }
    }

    @Test
    void offlineDayIsStoredOnceAndPulledBack() {
        UUID foodId = UUID.randomUUID();
        UUID entryId = UUID.randomUUID();
        UUID weightId = UUID.randomUUID();
        SyncPushRequest push = new SyncPushRequest(null, null, null,
                List.of(food(foodId, "Ciorbă de burtă", t0)),
                List.of(entry(entryId, foodId, "lunch", "350", t0)),
                List.of(new SyncBodyWeight(weightId, today, new BigDecimal("81.647"), t0)),
                null);

        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);
        assertThat(syncService.push(user, push).results()).extracting(SyncItemResult::status).containsOnly(Status.APPLIED);

        SyncPullResponse pull = syncService.pull(user.getId(), null);
        assertThat(pull.foods()).singleElement().satisfies(f -> {
            assertThat(f.id()).isEqualTo(foodId);
            assertThat(f.name()).isEqualTo("Ciorbă de burtă");
            assertThat(f.servingGrams()).isEqualByComparingTo("350");
        });
        assertThat(pull.foodEntries()).singleElement().satisfies(e -> {
            assertThat(e.foodId()).isEqualTo(foodId);
            assertThat(e.meal()).isEqualTo("lunch");
            assertThat(e.loggedOn()).isEqualTo(today);
            assertThat(e.quantityGrams()).isEqualByComparingTo("350");
            assertThat(e.kcalPer100g()).isEqualByComparingTo("62.5");
            assertThat(e.modifiedAt()).isEqualTo(t0);
        });
        assertThat(pull.bodyWeights()).singleElement().satisfies(w -> assertThat(w.weightKg()).isEqualByComparingTo("81.647"));
    }

    @Test
    void lastWriteWinsAndAStaleClientGetsTheServerVersionBack() {
        UUID entryId = UUID.randomUUID();
        assertThat(pushEntry(entry(entryId, null, "lunch", "200", t0.plusMinutes(10)))).isEqualTo(Status.APPLIED);
        jdbc.update("UPDATE food_log_entries SET updated_at = now() - interval '1 hour' WHERE id = ?", entryId);
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        assertThat(pushEntry(entry(entryId, null, "dinner", "100", t0.plusMinutes(5)))).isEqualTo(Status.STALE);
        assertThat(syncService.pull(user.getId(), cursor).foodEntries()).singleElement().satisfies(e -> {
            assertThat(e.meal()).isEqualTo("lunch");
            assertThat(e.quantityGrams()).isEqualByComparingTo("200");
        });

        assertThat(pushEntry(entry(entryId, null, "dinner", "100", t0.plusMinutes(20)))).isEqualTo(Status.APPLIED);
        assertThat(jdbc.queryForObject("SELECT meal FROM food_log_entries WHERE id = ?", String.class, entryId))
                .isEqualTo("dinner");
    }

    @Test
    void deletingAFoodKeepsTheEntriesLoggedFromIt() {
        UUID foodId = UUID.randomUUID();
        UUID entryId = UUID.randomUUID();
        syncService.push(user, new SyncPushRequest(null, null, null, List.of(food(foodId, "Sarmale", t0)),
                List.of(entry(entryId, foodId, "dinner", "300", t0)), null, null));
        OffsetDateTime cursor = syncService.pull(user.getId(), null).cursor();

        SyncPushResponse response = syncService.push(user, new SyncPushRequest(null, null, null,
                List.of(new SyncDeletion("food", foodId, t0.plusMinutes(1)))));
        assertThat(response.results()).extracting(SyncItemResult::status).containsExactly(Status.APPLIED);

        assertThat(jdbc.queryForObject("SELECT food_id FROM food_log_entries WHERE id = ?", UUID.class, entryId)).isNull();
        assertThat(jdbc.queryForObject("SELECT food_name FROM food_log_entries WHERE id = ?", String.class, entryId))
                .isEqualTo("Ciorbă de burtă");
        assertThat(syncService.pull(user.getId(), cursor).deletions())
                .singleElement().satisfies(d -> {
                    assertThat(d.entityType()).isEqualTo("food");
                    assertThat(d.id()).isEqualTo(foodId);
                });
        // A stale edit made before the deletion doesn't bring the food back.
        assertThat(syncService.push(user, new SyncPushRequest(null, null, null, List.of(food(foodId, "Sarmale", t0.plusSeconds(30))),
                null, null, null)).results().get(0).status()).isEqualTo(Status.STALE);
    }

    @Test
    void otherUsersFoodsAndEntriesAreOffLimits() {
        User bob = newUser();
        UUID aliceFood = UUID.randomUUID();
        UUID aliceEntry = UUID.randomUUID();
        syncService.push(user, new SyncPushRequest(null, null, null, List.of(food(aliceFood, "Alice's cake", t0)),
                List.of(entry(aliceEntry, aliceFood, "snack", "100", t0)), null, null));

        UUID bobEntry = UUID.randomUUID();
        SyncPushResponse response = syncService.push(bob, new SyncPushRequest(null, null, null,
                List.of(food(aliceFood, "hijacked", t0.plusMinutes(1))),
                List.of(entry(aliceEntry, null, "snack", "1", t0.plusMinutes(1)),
                        entry(bobEntry, aliceFood, "snack", "100", t0)),
                null, List.of(new SyncDeletion("food_entry", aliceEntry, t0.plusMinutes(2)))));

        assertThat(response.results()).extracting(SyncItemResult::status)
                .containsExactly(Status.REJECTED, Status.REJECTED, Status.APPLIED, Status.REJECTED);
        // Bob's entry is kept, but not linked to Alice's food.
        assertThat(jdbc.queryForObject("SELECT food_id FROM food_log_entries WHERE id = ?", UUID.class, bobEntry)).isNull();
        assertThat(jdbc.queryForObject("SELECT name FROM foods WHERE id = ?", String.class, aliceFood)).isEqualTo("Alice's cake");
        assertThat(syncService.pull(bob.getId(), null).foods()).isEmpty();
    }

    @Test
    void entriesMayLinkToOpenFoodFactsProducts() {
        String barcode = "990" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L);
        offBarcodes.add(barcode);
        UUID offId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO foods (id, source, barcode, name, kcal_per_100g, protein_per_100g, carbs_per_100g, fat_per_100g)
                VALUES (?, 'off', ?, 'Iaurt', 60, 4, 5, 3)
                """, offId, barcode);
        UUID entryId = UUID.randomUUID();

        assertThat(pushEntry(entry(entryId, offId, "breakfast", "150", t0))).isEqualTo(Status.APPLIED);
        assertThat(jdbc.queryForObject("SELECT food_id FROM food_log_entries WHERE id = ?", UUID.class, entryId)).isEqualTo(offId);
        // ...but a product isn't anyone's custom food.
        assertThat(syncService.push(user, new SyncPushRequest(null, null, null, List.of(food(offId, "mine now", t0)),
                null, null, null)).results().get(0).status()).isEqualTo(Status.REJECTED);
        assertThat(syncService.pull(user.getId(), null).foods()).isEmpty();
    }

    @Test
    void invalidValuesAreRejectedOneByOne() {
        UUID good = UUID.randomUUID();
        SyncPushResponse response = syncService.push(user, new SyncPushRequest(null, null, null, null,
                List.of(entry(UUID.randomUUID(), null, "brunch", "100", t0),
                        entry(UUID.randomUUID(), null, "lunch", "0", t0),
                        new SyncFoodEntry(UUID.randomUUID(), LocalDate.of(1970, 1, 1), "lunch", null, "x", null,
                                BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, t0),
                        entry(good, null, "lunch", "100", t0)),
                List.of(new SyncBodyWeight(UUID.randomUUID(), today, new BigDecimal("12"), t0)),
                null));

        assertThat(response.results()).extracting(SyncItemResult::status)
                .containsExactly(Status.REJECTED, Status.REJECTED, Status.REJECTED, Status.APPLIED, Status.REJECTED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM food_log_entries WHERE user_id = ?", Long.class, user.getId()))
                .isEqualTo(1);
    }

    @Test
    void goalsApplyFromTheirDayAndArePulledComplete() {
        goalService.setGoal(user.getId(), new NutritionGoalRequest(today, 2500, 180, 250, 80));
        goalService.setGoal(user.getId(), new NutritionGoalRequest(today, 2300, 180, 220, 75));
        jdbc.update("""
                INSERT INTO nutrition_goals (user_id, effective_from, kcal, protein_g, carbs_g, fat_g)
                VALUES (?, ?, 2800, 160, 330, 90)
                """, user.getId(), today.minusDays(30));

        assertThat(syncService.pull(user.getId(), OffsetDateTime.now()).nutritionGoals())
                .extracting(SyncNutritionGoal::effectiveFrom, SyncNutritionGoal::kcal)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(today.minusDays(30), 2800),
                        org.assertj.core.groups.Tuple.tuple(today, 2300));

        assertThatThrownBy(() -> goalService.setGoal(user.getId(), new NutritionGoalRequest(today.minusDays(5), 2000, 1, 1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ helpers

    private User newUser() {
        User u = userRepository.save(new User("nutrition-" + UUID.randomUUID() + "@example.com", "irrelevant-hash"));
        userIds.add(u.getId());
        return u;
    }

    private Status pushEntry(SyncFoodEntry entry) {
        return syncService.push(user, new SyncPushRequest(null, null, null, null, List.of(entry), null, null))
                .results().get(0).status();
    }

    private static SyncFood food(UUID id, String name, OffsetDateTime modifiedAt) {
        return new SyncFood(id, name, null, new BigDecimal("62.5"), new BigDecimal("5.1"), new BigDecimal("3.2"),
                new BigDecimal("3.4"), new BigDecimal("350"), "1 bol", modifiedAt);
    }

    private SyncFoodEntry entry(UUID id, UUID foodId, String meal, String grams, OffsetDateTime modifiedAt) {
        return new SyncFoodEntry(id, today, meal, foodId, "Ciorbă de burtă", null, new BigDecimal(grams),
                new BigDecimal("62.5"), new BigDecimal("5.1"), new BigDecimal("3.2"), new BigDecimal("3.4"), modifiedAt);
    }
}
