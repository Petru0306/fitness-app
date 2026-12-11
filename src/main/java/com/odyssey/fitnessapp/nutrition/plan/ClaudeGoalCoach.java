package com.odyssey.fitnessapp.nutrition.plan;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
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
import java.util.Locale;

/**
 * The daily-targets coach on Claude (text in, structured advice out). The answers are sent to the
 * Anthropic API for this one request and not stored here. Disabled without ANTHROPIC_API_KEY.
 */
@Component
public class ClaudeGoalCoach implements GoalCoach {

    private static final Logger log = LoggerFactory.getLogger(ClaudeGoalCoach.class);

    static final String SYSTEM_PROMPT = """
            You are the nutrition coach of a strength-training app used in Romania. The user answered a short
            questionnaire and described, in their own words, the body or result they want. Read the description
            together with the answers and choose: the goal (lose fat, body recomposition, maintain, build muscle),
            a pace, a realistic target weight if one is implied, a protein intake and a carbohydrate preference.
            The app computes the calories and macros from your choices with standard formulas, so never state
            calorie or gram numbers yourself.

            Be realistic and kind. Translate vague or aesthetic wishes ("abdomen vizibil", "ca un atlet",
            "mai definit") into a sensible goal for this person's size, age and training. If they already chose a
            goal, pace, target weight or eating preference in the questionnaire, the app keeps their choice; still
            choose a value for every field, and if their choice clearly conflicts with the description, say so
            kindly in the summary.
            Prefer sustainable paces. If the description aims for an unhealthy body (very low body fat, very fast
            loss), mentions disordered eating, a medical condition, pregnancy, or the person is under 18, choose a
            cautious plan (maintain or slow) and say so gently in the warning, suggesting a doctor or dietitian
            where appropriate. Write the summary, tips and warning in Romanian, addressing the user as "tu".""";

    private final String model;
    private final AnthropicClient client;

    public ClaudeGoalCoach(@Value("${app.meal-scan.api-key:}") String apiKey,
                           @Value("${app.goal-coach.model}") String model) {
        this.model = model;
        this.client = apiKey.isBlank() ? null : AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(60))
                .maxRetries(2)
                .build();
    }

    @Override
    public boolean isConfigured() {
        return client != null;
    }

    @Override
    public CoachAdvice advise(GoalQuestionnaire answers) {
        if (client == null) throw new IllegalStateException("The goal coach is not configured");
        StructuredMessage<CoachAdvice> response;
        try {
            response = client.messages().create(request(model, answers));
        } catch (AnthropicException e) {
            log.warn("Goal coach request failed: {}", e.toString());
            throw new GoalCoachUnavailableException("The goal coach failed", e);
        }
        if (response.stopReason().filter(StopReason.REFUSAL::equals).isPresent()
                || response.stopReason().filter(StopReason.MAX_TOKENS::equals).isPresent()) {
            throw new GoalCoachUnavailableException("The goal coach gave no usable answer", null);
        }
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .findFirst()
                .orElseThrow(() -> new GoalCoachUnavailableException("The goal coach returned no answer", null));
    }

    /** The request for one questionnaire; building it validates the output schema locally. */
    static StructuredMessageCreateParams<CoachAdvice> request(String model, GoalQuestionnaire answers) {
        return MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .outputConfig(StructuredOutputConfig.<CoachAdvice>builder()
                        .format(CoachAdvice.class)
                        .effort(OutputConfig.Effort.MEDIUM)
                        .build())
                // If a safety classifier declines, the API retries on its recommended fallback model.
                .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .addUserMessage(describe(answers))
                .build();
    }

    /** The answers as plain text for the model; the description is quoted, as the user's words. */
    static String describe(GoalQuestionnaire a) {
        StringBuilder text = new StringBuilder("Questionnaire answers:\n");
        text.append("- sex: ").append(a.sex() == GoalQuestionnaire.Sex.MALE ? "male" : "female").append('\n');
        text.append("- age: ").append(a.age()).append('\n');
        text.append("- height: ").append(format(a.heightCm())).append(" cm\n");
        text.append("- weight: ").append(format(a.weightKg())).append(" kg\n");
        text.append("- body fat: ").append(a.bodyFatPercent() == null ? "unknown" : format(a.bodyFatPercent()) + " %").append('\n');
        text.append("- daily movement outside the gym: ").append(switch (a.occupation()) {
            case SEDENTARY -> "mostly sitting";
            case STANDING -> "on their feet a lot";
            case PHYSICAL -> "physical work";
        }).append('\n');
        text.append("- training: ").append(a.trainingSessionsPerWeek()).append(" sessions a week, about ")
                .append(a.trainingMinutes()).append(" minutes each (strength training)\n");
        text.append("- goal chosen: ").append(a.goal() == null ? "none, read it from the description" : a.goal().name()).append('\n');
        text.append("- pace chosen: ").append(a.pace() == null ? "none" : a.pace().name()).append('\n');
        text.append("- target weight: ").append(a.targetWeightKg() == null ? "none given" : format(a.targetWeightKg()) + " kg").append('\n');
        text.append("- eating preference: ").append(a.carbPreference() == null ? "none" : a.carbPreference().name()).append('\n');
        text.append("\nIn their own words (may be Romanian):\n<description>\n")
                .append(a.description().strip())
                .append("\n</description>");
        return text.toString();
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }
}
