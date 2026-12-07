package com.odyssey.fitnessapp.nutrition.scan;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClaudeMealVisionTest {

    @Test
    void theRequestAndItsOutputSchemaAreValid() {
        // Building validates the schema derived from ScannedMeal against what structured outputs support.
        var params = ClaudeMealVision.request("claude-opus-5-5", MealScanIntegrationTest.JPEG);
        assertThat(params.rawParams().model().asString()).isEqualTo("claude-opus-5-5");
        assertThat(params.rawParams().outputConfig()).isPresent();
    }

    @Test
    void withoutAnApiKeyTheModelIsNotConfigured() {
        assertThat(new ClaudeMealVision("", "claude-opus-5-5").isConfigured()).isFalse();
    }
}
