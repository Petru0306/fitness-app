package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.nutrition.plan.GoalPlanResponse.CoachStatus;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.BodyGoal;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.CarbPreference;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Occupation;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Pace;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;
import com.odyssey.fitnessapp.user.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** The plan flow on the real database, with a scripted coach instead of the Claude API. */
@SpringBootTest
class GoalPlanIntegrationTest {

    @DynamicPropertySource
    static void limits(DynamicPropertyRegistry registry) {
        registry.add("app.goal-coach.daily-limit", () -> "2");
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        ScriptedCoach scriptedCoach() {
            return new ScriptedCoach();
        }
    }

    static class ScriptedCoach implements GoalCoach {
        volatile boolean configured = true;
        volatile Supplier<CoachAdvice> answer;
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public CoachAdvice advise(GoalQuestionnaire answers) {
            calls.incrementAndGet();
            return answer.get();
        }
    }

    static final CoachAdvice CUT = new CoachAdvice(BodyGoal.LOSE_FAT, Pace.SLOW, 72, 2.3,
            CarbPreference.LOWER_CARB, "Vrei să slăbești și să se vadă abdomenul.",
            List.of("  Proteine la fiecare masă. ", "", "Pași zilnici", "Somn", "Al patrulea"), " ");

    @Autowired private GoalPlanService service;
    @Autowired private ScriptedCoach coach;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID> userIds = new ArrayList<>();
    private User user;

    @BeforeEach
    void setUp() {
        coach.configured = true;
        coach.answer = () -> CUT;
        coach.calls.set(0);
        User u = new User("plan-" + UUID.randomUUID() + "@example.com", "x");
        user = userRepository.save(u);
        userIds.add(user.getId());
    }

    @AfterEach
    void tearDown() {
        userIds.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    private static GoalQuestionnaire answers(BodyGoal goal, String description) {
        return new GoalQuestionnaire(Sex.MALE, 30, 180, 80, null, Occupation.SEDENTARY, 4, 60,
                goal, null, null, null, description);
    }

    @Test
    void withoutADescriptionTheModelIsNotAsked() {
        GoalPlanResponse plan = service.plan(user.getId(), answers(BodyGoal.MAINTAIN, "  "));
        assertThat(coach.calls).hasValue(0);
        assertThat(plan.coachStatus()).isEqualTo(CoachStatus.NOT_ASKED);
        assertThat(plan.coach()).isNull();
        assertThat(plan.kcal()).isEqualTo(2330);
        assertThat(plan.coachRemainingToday()).isEqualTo(2);
    }

    @Test
    void theCoachFillsWhatTheUserLeftOpenButTheirChoicesWin() {
        GoalPlanResponse open = service.plan(user.getId(), answers(null, "abdomen vizibil până la vară"));
        assertThat(open.coachStatus()).isEqualTo(CoachStatus.USED);
        assertThat(open.goal()).isEqualTo(BodyGoal.LOSE_FAT);
        assertThat(open.pace()).isEqualTo(Pace.SLOW);
        assertThat(open.carbPreference()).isEqualTo(CarbPreference.LOWER_CARB);
        assertThat(open.targetWeightKg()).isEqualTo(72);
        assertThat(open.proteinPerKg()).isEqualTo(2.3);
        assertThat(open.coach().tips()).containsExactly("Proteine la fiecare masă.", "Pași zilnici", "Somn");
        assertThat(open.coach().warning()).isNull();
        assertThat(open.coachRemainingToday()).isEqualTo(1);

        GoalPlanResponse chosen = service.plan(user.getId(), answers(BodyGoal.BUILD_MUSCLE, "mai mult mușchi"));
        assertThat(chosen.goal()).isEqualTo(BodyGoal.BUILD_MUSCLE);
        assertThat(chosen.adjustmentKcal()).isPositive();
    }

    @Test
    void theDailyLimitStopsModelRequestsButStillGivesAPlan() {
        service.plan(user.getId(), answers(null, "a"));
        service.plan(user.getId(), answers(null, "b"));
        GoalPlanResponse third = service.plan(user.getId(), answers(null, "c"));
        assertThat(coach.calls).hasValue(2);
        assertThat(third.coachStatus()).isEqualTo(CoachStatus.LIMIT_REACHED);
        assertThat(third.goal()).isEqualTo(BodyGoal.MAINTAIN);
        assertThat(third.coachRemainingToday()).isZero();
    }

    @Test
    void aFailedModelRequestIsNotCounted() {
        coach.answer = () -> {
            throw new GoalCoachUnavailableException("down", null);
        };
        GoalPlanResponse plan = service.plan(user.getId(), answers(BodyGoal.LOSE_FAT, "slab"));
        assertThat(plan.coachStatus()).isEqualTo(CoachStatus.UNAVAILABLE);
        assertThat(plan.goal()).isEqualTo(BodyGoal.LOSE_FAT);
        assertThat(plan.coachRemainingToday()).isEqualTo(2);
    }

    @Test
    void anImplausibleTargetFromTheModelIsIgnored() {
        assertThat(GoalPlanService.plausibleTarget(0, 80)).isNull();
        assertThat(GoalPlanService.plausibleTarget(40, 80)).isNull();
        assertThat(GoalPlanService.plausibleTarget(72.34, 80)).isEqualTo(72.3);
    }

    @Test
    void withoutAnApiKeyTheDescriptionIsSkipped() {
        coach.configured = false;
        GoalPlanResponse plan = service.plan(user.getId(), answers(BodyGoal.RECOMP, "definit"));
        assertThat(coach.calls).hasValue(0);
        assertThat(plan.coachStatus()).isEqualTo(CoachStatus.UNAVAILABLE);
        assertThat(service.status(user.getId()).coachEnabled()).isFalse();
    }
}
