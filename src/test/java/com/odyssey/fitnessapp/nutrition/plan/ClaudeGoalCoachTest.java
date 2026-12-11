package com.odyssey.fitnessapp.nutrition.plan;

import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Occupation;
import com.odyssey.fitnessapp.nutrition.plan.GoalQuestionnaire.Sex;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClaudeGoalCoachTest {

    private static final GoalQuestionnaire ANSWERS = new GoalQuestionnaire(Sex.FEMALE, 28, 168, 64.5, 27.0,
            Occupation.STANDING, 3, 50, null, null, null, null, "Vreau să arăt mai tonifiată, nu mai slabă.");

    @Test
    void theRequestAndItsOutputSchemaAreValid() {
        // Building validates the schema derived from CoachAdvice against what structured outputs support.
        var params = ClaudeGoalCoach.request("claude-opus-5-5", ANSWERS);
        assertThat(params.rawParams().model().asString()).isEqualTo("claude-opus-5-5");
        assertThat(params.rawParams().outputConfig()).isPresent();
    }

    @Test
    void theAnswersAreDescribedWithTheUsersWordsQuoted() {
        String text = ClaudeGoalCoach.describe(ANSWERS);
        assertThat(text).contains("- sex: female", "- weight: 64.5 kg", "- body fat: 27.0 %",
                "3 sessions a week", "none, read it from the description",
                "<description>\nVreau să arăt mai tonifiată, nu mai slabă.\n</description>");
    }

    @Test
    void withoutAnApiKeyTheCoachIsNotConfigured() {
        assertThat(new ClaudeGoalCoach("", "claude-opus-5-5").isConfigured()).isFalse();
    }
}
