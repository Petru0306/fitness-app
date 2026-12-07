package com.odyssey.fitnessapp.nutrition.scan;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.StructuredOutputConfig;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Base64;
import java.util.List;

/**
 * Meal photo estimates from Claude (vision + structured output). The photo is sent to the
 * Anthropic API and not kept on this server. Disabled when ANTHROPIC_API_KEY is not set.
 */
@Component
public class ClaudeMealVision implements MealVision {

    private static final Logger log = LoggerFactory.getLogger(ClaudeMealVision.class);

    static final String SYSTEM_PROMPT = """
            You estimate the nutrition of a meal from one photo, for a calorie-tracking app used in Romania.
            List each distinct food or drink you can see with its portion weight as served, in grams, and its
            typical nutrient values per 100 g in that state (cooked, fried, with sauce, etc.). Judge portion
            size from plates, cutlery, packaging and hands in the picture. When unsure between two
            interpretations, pick the most common one for a Romanian home or restaurant meal. Count visible
            sauces, oils and dressings as their own items when they add meaningful calories.
            The user will review every value, so give your best single estimate rather than ranges.
            If the photo shows no food, return no items and say so in the note.""";

    private final String model;
    private final AnthropicClient client;

    public ClaudeMealVision(@Value("${app.meal-scan.api-key:}") String apiKey,
                            @Value("${app.meal-scan.model}") String model) {
        this.model = model;
        this.client = apiKey.isBlank() ? null : AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(90))
                .maxRetries(2)
                .build();
    }

    @Override
    public boolean isConfigured() {
        return client != null;
    }

    @Override
    public ScannedMeal scan(byte[] jpeg) {
        if (client == null) throw new IllegalStateException("Meal scan is not configured");
        StructuredMessageCreateParams<ScannedMeal> params = request(model, jpeg);
        StructuredMessage<ScannedMeal> response;
        try {
            response = client.messages().create(params);
        } catch (AnthropicException e) {
            log.warn("Meal scan request failed: {}", e.toString());
            throw new MealVisionUnavailableException("The meal scan service failed", e);
        }
        if (response.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
            return new ScannedMeal(List.of(), "Poza nu a putut fi analizată. Adaugă alimentele manual.");
        }
        if (response.stopReason().filter(StopReason.MAX_TOKENS::equals).isPresent()) {
            throw new MealVisionUnavailableException("The meal scan answer was cut off", null);
        }
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .findFirst()
                .orElseThrow(() -> new MealVisionUnavailableException("The meal scan returned no answer", null));
    }

    /** The request for one photo; building it validates the output schema locally. */
    static StructuredMessageCreateParams<ScannedMeal> request(String model, byte[] jpeg) {
        return MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .outputConfig(StructuredOutputConfig.<ScannedMeal>builder()
                        .format(ScannedMeal.class)
                        .effort(OutputConfig.Effort.MEDIUM)
                        .build())
                // If a safety classifier declines, the API retries on its recommended fallback model.
                .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .addUserMessageOfContentBlockParams(List.of(
                        ContentBlockParam.ofImage(Base64ImageSource.builder()
                                .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                                .data(Base64.getEncoder().encodeToString(jpeg))
                                .build()),
                        ContentBlockParam.ofText("Estimate this meal.")))
                .build();
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }
}
