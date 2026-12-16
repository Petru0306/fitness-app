package com.odyssey.fitnessapp.nutrition.scan;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClaudeMealVisionTest {

    @Test
    void theRequestAndItsOutputSchemaAreValid() {
        // Building validates the schema derived from ScannedMeal against what structured outputs support.
        var params = ClaudeMealVision.request("claude-opus-5-5", new MealInput(MealScanIntegrationTest.JPEG, null));
        assertThat(params.rawParams().model().asString()).isEqualTo("claude-opus-5-5");
        assertThat(params.rawParams().outputConfig()).isPresent();
    }

    @Test
    void photoDescriptionOrBothMakeOneUserMessage() {
        var photoOnly = ClaudeMealVision.request("m", new MealInput(MealScanIntegrationTest.JPEG, null));
        var textOnly = ClaudeMealVision.request("m", new MealInput(null, "  2 ouă ochiuri în unt  "));
        var both = ClaudeMealVision.request("m", new MealInput(MealScanIntegrationTest.JPEG, "fără sos"));

        assertThat(photoOnly.rawParams().messages().getFirst().content().asContentBlockParams()).hasSize(2);
        assertThat(textOnly.rawParams().messages().getFirst().content().asContentBlockParams()).hasSize(1);
        assertThat(both.rawParams().messages().getFirst().content().asContentBlockParams()).hasSize(2);
        assertThat(ClaudeMealVision.userText(new MealInput(null, "  2 ouă ochiuri în unt  ")))
                .contains("there is no photo").contains("<description>\n2 ouă ochiuri în unt\n</description>");
        assertThat(ClaudeMealVision.userText(new MealInput(MealScanIntegrationTest.JPEG, "fără sos"))).contains("in the photo");
    }

    @Test
    void aMealNeedsAPhotoOrADescription() {
        assertThatThrownBy(() -> new MealInput(null, "  ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void withoutAnApiKeyTheModelIsNotConfigured() {
        assertThat(new ClaudeMealVision("", "claude-opus-5-5").isConfigured()).isFalse();
    }
}
