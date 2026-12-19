package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.auth.UserRepository;
import com.odyssey.fitnessapp.user.User;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * The tools an AI app sees. Each belongs to a scope and is refused without it, with words the model
 * can pass on to the user. All tools stay listed whatever the scopes, since apps cache the list.
 */
@Component
public class ConnectorTools {

    static final String ACCESS = "access";

    private static final Logger log = LoggerFactory.getLogger(ConnectorTools.class);

    private static final int DEFAULT_DAYS = 90;
    private static final int MAX_DAYS = 730;

    record Period(LocalDate from, LocalDate to) {
    }

    record WorkoutsQuery(LocalDate from, LocalDate to, Integer limit) {
    }

    record ExerciseQuery(UUID exerciseId, LocalDate from, LocalDate to) {
    }

    record SearchQuery(String query, String muscle, String equipment) {
    }

    record Nothing() {
    }

    record Created(UUID id, String note) {
    }

    private final ConnectorReads reads;
    private final PlanWriter plans;
    private final UserRepository users;
    private final ConnectorSettings settings;
    private final Validator validator;
    private final JsonMapper json = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .changeDefaultPropertyInclusion(v -> v.withValueInclusion(JsonInclude.Include.NON_NULL))
            // A misspelt argument must be said, not silently dropped.
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public ConnectorTools(ConnectorReads reads, PlanWriter plans, UserRepository users, ConnectorSettings settings,
                          Validator validator) {
        this.reads = reads;
        this.plans = plans;
        this.users = users;
        this.settings = settings;
        this.validator = validator;
    }

    List<SyncToolSpecification> all() {
        Map<String, Object> from = text("First day, YYYY-MM-DD. Default: " + DEFAULT_DAYS + " days before the last day.");
        Map<String, Object> to = text("Last day, YYYY-MM-DD, included. Default: today.");
        Map<String, Object> routineExercises = Map.of("type", "array", "minItems", 1, "maxItems", 20,
                "description", "The exercises, in order.",
                "items", object(Map.of(
                        "exercise_id", text("Id from search_exercises."),
                        "sets", number("Working sets.", 1, 10),
                        "reps_min", number("Bottom of the rep range; leave out for a single target.", 1, 600),
                        "reps_max", number("Top of the rep range. For holds such as planks: seconds.", 1, 600),
                        "rest_seconds", number("Fixed rest. Leave out (recommended): the app sizes the rest itself.", 0, 900),
                        "superset_group", number("Same number on 2 or more neighbouring exercises = superset.", 1, 20)),
                        "exercise_id", "sets", "reps_max"));
        return List.of(
                read("list_workouts", "Workouts",
                        "Finished workouts, newest first, with every set: weight, reps, reps in reserve (6 = six or more).",
                        object(Map.of("from", from, "to", to, "limit", number("Most workouts to return. Default 10.", 1, ConnectorReads.MAX_WORKOUTS))),
                        ConnectorScope.TRAINING_READ, WorkoutsQuery.class, (user, q) -> {
                            Period p = period(q.from(), q.to(), MAX_DAYS);
                            int limit = q.limit() == null ? 10 : Math.clamp(q.limit(), 1, ConnectorReads.MAX_WORKOUTS);
                            return reads.workouts(user, p.from(), p.to(), limit);
                        }),
                read("get_exercise_progress", "Progress on an exercise",
                        "Every workout that contains one exercise, newest first, with its sets and the best estimated one-rep max (Epley).",
                        object(Map.of("exercise_id", text("Id from search_exercises, list_workouts or list_routines."), "from", from, "to", to), "exercise_id"),
                        ConnectorScope.TRAINING_READ, ExerciseQuery.class, (user, q) -> {
                            if (q.exerciseId() == null) throw new IllegalArgumentException("exercise_id is required");
                            Period p = period(q.from(), q.to(), MAX_DAYS);
                            return reads.exerciseProgress(user, q.exerciseId(), p.from(), p.to());
                        }),
                read("get_muscle_progress", "Progress by muscle group",
                        "Per week (Monday) and muscle group: workouts, working sets and volume (weight x reps). Use this for questions "
                                + "about how a muscle group or the overall training evolved.",
                        object(Map.of("from", from, "to", to)),
                        ConnectorScope.TRAINING_READ, Period.class, (user, q) -> {
                            Period p = period(q.from(), q.to(), MAX_DAYS);
                            return reads.muscleProgress(user, p.from(), p.to());
                        }),
                read("get_personal_records", "Personal records",
                        "All-time records per exercise: max_weight, estimated_1rm, max_set_volume (weight x reps of one set).",
                        object(Map.of()), ConnectorScope.TRAINING_READ, Nothing.class, (user, q) -> reads.records(user)),
                read("list_routines", "Routines", "The user's routines with their exercises and targets.",
                        object(Map.of()), ConnectorScope.TRAINING_READ, Nothing.class,
                        (user, q) -> Map.of("routines", reads.routines(user))),
                read("list_splits", "Splits",
                        "The user's training plans: routines done in rotation, not tied to weekdays. At most one is active.",
                        object(Map.of()), ConnectorScope.TRAINING_READ, Nothing.class, (user, q) -> Map.of("splits", reads.splits(user))),
                read("search_exercises", "Exercise library",
                        "Finds exercises in the app's library (about 880) and the user's own. Names are in English. At least one argument.",
                        object(Map.of("query", text("English words, all of which must match the name, muscles or equipment, e.g. \"incline press\"."),
                                "muscle", text("Muscle group (chest, back, shoulders, legs, biceps, triceps, core, glutes, calves, forearms, neck) or "
                                        + "muscle (lats, middle_back, lower_back, traps, quadriceps, hamstrings, adductors, abductors, abdominals)."),
                                "equipment", text("barbell, dumbbell, cable, machine, body_only, kettlebells, bands, ez_curl_bar, exercise_ball, medicine_ball, foam_roll or other."))),
                        ConnectorScope.TRAINING_READ, SearchQuery.class, (user, q) -> {
                            String query = blankToNull(q.query()), muscle = blankToNull(q.muscle()), equipment = blankToNull(q.equipment());
                            if (query == null && muscle == null && equipment == null) {
                                throw new IllegalArgumentException("Give a query, a muscle or an equipment");
                            }
                            return reads.searchExercises(user, query, muscle, equipment);
                        }),
                write("create_routine", "Add a routine",
                        "Adds one new routine to the app. Existing routines can't be changed. Agree on the exercises with the user first.",
                        object(Map.of("name", text("Short name, at most 60 characters."), "exercises", routineExercises), "name", "exercises"),
                        PlanWriter.NewRoutine.class, (user, plan) -> new Created(plans.createRoutine(user, plan),
                                "Saved. It appears on the phone after the next sync.")),
                write("create_split", "Add a split",
                        "Adds a new training split: 1 to 7 days, each saved as a new routine, done in rotation. Use this instead of "
                                + "create_routine for a whole plan. Agree on the plan with the user first.",
                        object(Map.of("name", text("Short name, at most 60 characters."),
                                "days", Map.of("type", "array", "minItems", 1, "maxItems", 7, "description", "The days, in order.",
                                        "items", object(Map.of("name", text("Name of the day, e.g. \"Upper A\"."),
                                                "exercises", routineExercises), "name", "exercises"))), "name", "days"),
                        PlanWriter.NewSplit.class, (user, plan) -> new Created(plans.createSplit(user, plan),
                                "Saved, not active. It appears on the phone after the next sync; the user starts it there, from Splits.")),
                read("get_nutrition", "Nutrition",
                        "Per logged day: calories, protein, carbs and fat eaten, with the targets in force. Days without food logged are "
                                + "missing, and a very low day is usually one not fully logged. At most " + ConnectorReads.MAX_NUTRITION_DAYS + " days.",
                        object(Map.of("from", from, "to", to)),
                        ConnectorScope.NUTRITION_READ, Period.class, (user, q) -> {
                            Period p = period(q.from(), q.to(), ConnectorReads.MAX_NUTRITION_DAYS);
                            return Map.of("days", reads.nutrition(user, p.from(), p.to()));
                        }),
                read("get_body_weight", "Body weight", "Body weight per day it was measured.",
                        object(Map.of("from", from, "to", to)),
                        ConnectorScope.NUTRITION_READ, Period.class, (user, q) -> {
                            Period p = period(q.from(), q.to(), MAX_DAYS);
                            return reads.bodyWeight(user, p.from(), p.to());
                        }));
    }

    private <A> SyncToolSpecification read(String name, String title, String description, Map<String, Object> schema,
                                           ConnectorScope scope, Class<A> arguments, BiFunction<User, A, Object> action) {
        return tool(name, title, description, schema, scope, arguments, action);
    }

    private <A> SyncToolSpecification write(String name, String title, String description, Map<String, Object> schema,
                                            Class<A> arguments, BiFunction<User, A, Object> action) {
        return tool(name, title, description, schema, ConnectorScope.PLANS_WRITE, arguments, action);
    }

    private <A> SyncToolSpecification tool(String name, String title, String description, Map<String, Object> schema,
                                           ConnectorScope scope, Class<A> arguments, BiFunction<User, A, Object> action) {
        boolean readOnly = scope != ConnectorScope.PLANS_WRITE;
        Tool tool = Tool.builder().name(name).title(title).description(description).inputSchema(schema)
                .annotations(new ToolAnnotations(title, readOnly, false, readOnly, false, null))
                .build();
        return new SyncToolSpecification(tool, (context, request) -> {
            long start = System.nanoTime();
            CallToolResult result = call(name, scope, arguments, action, context, request);
            // Who and what, never the arguments or the answer: those are the user's data.
            log.info("Connector tool {}: {} in {} ms (connection {})", name, Boolean.TRUE.equals(result.isError()) ? "refused" : "ok",
                    (System.nanoTime() - start) / 1_000_000, ((ConnectorGrantService.Access) context.get(ACCESS)).grantId());
            return result;
        });
    }

    private <A> CallToolResult call(String name, ConnectorScope scope, Class<A> arguments, BiFunction<User, A, Object> action,
                                    McpTransportContext context, CallToolRequest request) {
        ConnectorGrantService.Access access = (ConnectorGrantService.Access) context.get(ACCESS);
        if (!access.scopes().contains(scope)) {
            return error("The user did not allow this (" + scope.value() + "). To allow it, they disconnect and reconnect "
                    + "Odyssey and tick it on the sign-in page.");
        }
        try {
            A args = json.convertValue(request.arguments() == null ? Map.of() : request.arguments(), arguments);
            Set<ConstraintViolation<A>> violations = validator.validate(args);
            if (!violations.isEmpty()) {
                return error("Invalid arguments: " + violations.stream().map(v -> v.getPropertyPath() + " " + v.getMessage())
                        .sorted().collect(Collectors.joining("; ")));
            }
            User user = users.findById(access.userId()).orElseThrow();
            return CallToolResult.builder().addTextContent(json.writeValueAsString(action.apply(user, args))).isError(false).build();
        } catch (JacksonException e) {
            return error("Invalid arguments: " + e.getOriginalMessage());
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Connector tool {} failed", name, e);
            return error("Something went wrong on the server. Try again later.");
        }
    }

    private Period period(LocalDate from, LocalDate to, int maxDays) {
        LocalDate last = to == null ? LocalDate.now(settings.timeZone()) : to;
        LocalDate first = from == null ? last.minusDays(DEFAULT_DAYS - 1L) : from;
        if (first.isAfter(last)) {
            throw new IllegalArgumentException("from must not be after to");
        }
        if (first.plusDays(maxDays).isBefore(last)) {
            throw new IllegalArgumentException("At most " + maxDays + " days at once; ask for a shorter period");
        }
        return new Period(first, last);
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().addTextContent(message).isError(true).build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static Map<String, Object> text(String description) {
        return Map.of("type", "string", "description", description);
    }

    private static Map<String, Object> number(String description, int min, int max) {
        return Map.of("type", "integer", "description", description, "minimum", min, "maximum", max);
    }

    private static Map<String, Object> object(Map<String, Object> properties, String... required) {
        return Map.of("type", "object", "properties", properties, "required", List.of(required), "additionalProperties", false);
    }
}
