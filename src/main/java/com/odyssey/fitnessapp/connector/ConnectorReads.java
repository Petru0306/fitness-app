package com.odyssey.fitnessapp.connector;

import com.odyssey.fitnessapp.exercise.Exercise;
import com.odyssey.fitnessapp.exercise.ExerciseContent;
import com.odyssey.fitnessapp.exercise.ExerciseRepository;
import com.odyssey.fitnessapp.nutrition.NutritionGoal;
import com.odyssey.fitnessapp.nutrition.NutritionGoalRepository;
import com.odyssey.fitnessapp.user.User;
import com.odyssey.fitnessapp.user.WeightUnit;
import com.odyssey.fitnessapp.workout.PersonalRecordRepository;
import com.odyssey.fitnessapp.workout.Routine;
import com.odyssey.fitnessapp.workout.RoutineRepository;
import com.odyssey.fitnessapp.workout.Split;
import com.odyssey.fitnessapp.workout.SplitRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What the AI connector can read, always of one account, in compact shapes made for a model: days in
 * the configured zone, weights in the user's unit, only finished workouts. Anything that must not
 * leave (photos, account data, the training profile) has no method here.
 */
@Service
@Transactional(readOnly = true)
public class ConnectorReads {

    static final int MAX_WORKOUTS = 30;
    static final int MAX_FOUND_EXERCISES = 40;
    static final int MAX_NUTRITION_DAYS = 92;

    public record SetView(BigDecimal weight, int reps, Integer repsInReserve, Boolean warmup) {
    }

    public record PerformedExercise(UUID exerciseId, String exercise, String muscleGroup, List<SetView> sets) {
    }

    public record WorkoutView(LocalDate day, String routine, long minutes, List<PerformedExercise> exercises) {
    }

    /** {@code olderNotShown}: there are more workouts in the period than returned. */
    public record Workouts(String weightUnit, List<WorkoutView> workouts, boolean olderNotShown) {
    }

    public record ExerciseDay(LocalDate day, List<SetView> sets, BigDecimal bestEstimated1rm) {
    }

    public record ExerciseProgress(String exercise, String weightUnit, List<ExerciseDay> days) {
    }

    public record MuscleWeek(LocalDate weekStart, String muscleGroup, int workouts, int workingSets, long volume) {
    }

    public record MuscleProgress(String weightUnit, List<MuscleWeek> weeks) {
    }

    public record RecordView(UUID exerciseId, String exercise, String muscleGroup, String type, BigDecimal value, LocalDate day) {
    }

    public record Records(String weightUnit, List<RecordView> records) {
    }

    public record RoutineExerciseView(UUID exerciseId, String exercise, int sets, Integer repsMin, int repsMax,
                                      Integer restSeconds, Integer supersetGroup) {
    }

    public record RoutineView(UUID id, String name, List<RoutineExerciseView> exercises) {
    }

    public record SplitView(UUID id, String name, boolean active, List<String> days) {
    }

    public record ExerciseView(UUID id, String name, String muscleGroup, List<String> primaryMuscles,
                               List<String> secondaryMuscles, String equipment, String level, String category, Boolean custom) {
    }

    public record FoundExercises(List<ExerciseView> exercises, boolean moreNotShown) {
    }

    public record NutritionDay(LocalDate day, int kcal, int proteinGrams, int carbsGrams, int fatGrams,
                               NutritionTarget target) {
    }

    public record NutritionTarget(int kcal, int proteinGrams, int carbsGrams, int fatGrams) {
    }

    public record WeightDay(LocalDate day, BigDecimal weight) {
    }

    public record BodyWeights(String weightUnit, List<WeightDay> days) {
    }

    private record SetRow(UUID sessionId, LocalDate day, long minutes, String routine, UUID exerciseId, String exercise,
                          String muscleGroup, BigDecimal weightKg, int reps, Integer rir, boolean warmup) {
    }

    private final JdbcClient jdbc;
    private final ConnectorSettings settings;
    private final ExerciseRepository exercises;
    private final RoutineRepository routines;
    private final SplitRepository splits;
    private final PersonalRecordRepository records;
    private final NutritionGoalRepository goals;

    public ConnectorReads(JdbcClient jdbc, ConnectorSettings settings, ExerciseRepository exercises,
                          RoutineRepository routines, SplitRepository splits, PersonalRecordRepository records,
                          NutritionGoalRepository goals) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.exercises = exercises;
        this.routines = routines;
        this.splits = splits;
        this.records = records;
        this.goals = goals;
    }

    public Workouts workouts(User user, LocalDate from, LocalDate to, int limit) {
        // One more than shown, to know whether there are older ones.
        List<SetRow> rows = setRows("""
                s.id IN (SELECT w.id FROM workout_sessions w
                         WHERE w.user_id = :userId AND w.ended_at IS NOT NULL AND w.started_at >= :from AND w.started_at < :until
                         ORDER BY w.started_at DESC LIMIT :limit)
                """, Map.of("userId", user.getId(), "from", startOf(from), "until", startOf(to.plusDays(1)), "limit", limit + 1));
        List<WorkoutView> all = grouped(rows, SetRow::sessionId).stream()
                .map(session -> new WorkoutView(session.getFirst().day(), session.getFirst().routine(), session.getFirst().minutes(),
                        grouped(session, SetRow::exerciseId).stream()
                                .map(sets -> new PerformedExercise(sets.getFirst().exerciseId(), sets.getFirst().exercise(),
                                        sets.getFirst().muscleGroup(), setViews(sets, user.getWeightUnitPref())))
                                .toList()))
                .toList();
        return new Workouts(unit(user), all.stream().limit(limit).toList(), all.size() > limit);
    }

    public ExerciseProgress exerciseProgress(User user, UUID exerciseId, LocalDate from, LocalDate to) {
        Exercise exercise = exercises.findVisibleExercise(exerciseId, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Unknown exercise id " + exerciseId + "; find it with search_exercises"));
        WeightUnit unit = user.getWeightUnitPref();
        List<SetRow> rows = setRows("""
                s.user_id = :userId AND s.ended_at IS NOT NULL AND s.started_at >= :from AND s.started_at < :until
                AND ws.exercise_id = :exerciseId
                """, Map.of("userId", user.getId(), "from", startOf(from), "until", startOf(to.plusDays(1)), "exerciseId", exerciseId));
        return new ExerciseProgress(exercise.getName(), unit(user), grouped(rows, SetRow::sessionId).stream()
                .map(sets -> new ExerciseDay(sets.getFirst().day(), setViews(sets, unit), sets.stream()
                        .filter(s -> !s.warmup() && s.weightKg().signum() > 0)
                        .map(ConnectorReads::estimated1rm).max(Comparator.naturalOrder()).map(unit::fromKg).orElse(null)))
                .toList());
    }

    public MuscleProgress muscleProgress(User user, LocalDate from, LocalDate to) {
        WeightUnit unit = user.getWeightUnitPref();
        return new MuscleProgress(unit(user), jdbc.sql("""
                        SELECT date_trunc('week', s.started_at AT TIME ZONE :zone)::date AS week, mg.name AS muscle_group,
                               count(DISTINCT s.id) AS workouts, count(*) AS sets, sum(ws.weight * ws.reps) AS volume
                        FROM workout_sets ws
                        JOIN workout_sessions s ON s.id = ws.session_id
                        JOIN exercises e ON e.id = ws.exercise_id
                        JOIN muscle_groups mg ON mg.id = e.muscle_group_id
                        WHERE s.user_id = :userId AND s.ended_at IS NOT NULL AND NOT ws.is_warmup
                          AND s.started_at >= :from AND s.started_at < :until
                        GROUP BY 1, 2 ORDER BY 1, 2
                        """)
                .param("zone", settings.timeZone().getId()).param("userId", user.getId())
                .param("from", startOf(from)).param("until", startOf(to.plusDays(1)))
                .query((rs, n) -> new MuscleWeek(rs.getObject("week", LocalDate.class), rs.getString("muscle_group"),
                        rs.getInt("workouts"), rs.getInt("sets"),
                        unit.fromKg(rs.getBigDecimal("volume")).setScale(0, RoundingMode.HALF_UP).longValueExact()))
                .list());
    }

    public Records records(User user) {
        WeightUnit unit = user.getWeightUnitPref();
        return new Records(unit(user), records.findAllByUserId(user.getId()).stream()
                .map(r -> new RecordView(r.getExercise().getId(), r.getExercise().getName(),
                        r.getExercise().getMuscleGroup().getName(), r.getRecordType().toDbValue(), unit.fromKg(r.getValue()),
                        r.getAchievedAt().atZoneSameInstant(settings.timeZone()).toLocalDate()))
                .sorted(Comparator.comparing(RecordView::exercise).thenComparing(RecordView::type))
                .toList());
    }

    public List<RoutineView> routines(User user) {
        return allRoutines(user).stream()
                .map(r -> new RoutineView(r.getId(), r.getName(), r.getRoutineExercises().stream()
                        .map(e -> new RoutineExerciseView(e.getExercise().getId(), e.getExercise().getName(), e.getTargetSets(),
                                e.getTargetRepsMin(), e.getTargetReps(), e.getRestSeconds(), e.getSupersetGroup()))
                        .toList()))
                .sorted(Comparator.comparing(RoutineView::name))
                .toList();
    }

    public List<SplitView> splits(User user) {
        Map<UUID, String> names = allRoutines(user).stream().collect(Collectors.toMap(Routine::getId, Routine::getName));
        List<Split> all = splits.findAllByUserId(user.getId());
        // The active one is the one activated last (V23).
        UUID active = all.stream().filter(s -> s.getActivatedAt() != null)
                .max(Comparator.comparing(Split::getActivatedAt)).map(Split::getId).orElse(null);
        return all.stream()
                .map(s -> new SplitView(s.getId(), s.getName(), s.getId().equals(active),
                        s.getRoutineIds().stream().map(names::get).filter(Objects::nonNull).toList()))
                .sorted(Comparator.comparing(SplitView::name))
                .toList();
    }

    /** Every word of {@code query} has to appear in the name, muscles or equipment; the filters are exact. */
    public FoundExercises searchExercises(User user, String query, String muscle, String equipment) {
        List<String> words = query == null ? List.of()
                : Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")).filter(w -> !w.isEmpty()).toList();
        List<ExerciseView> found = exercises.findVisibleWithMuscleGroup(user.getId()).stream()
                .map(ConnectorReads::view)
                .filter(e -> muscle == null || muscle.equals(e.muscleGroup()) || e.primaryMuscles().contains(muscle))
                .filter(e -> equipment == null || equipment.equals(e.equipment()))
                .filter(e -> {
                    String text = (e.name() + " " + e.muscleGroup() + " " + String.join(" ", e.primaryMuscles()) + " "
                            + e.equipment()).toLowerCase(Locale.ROOT);
                    return words.stream().allMatch(text::contains);
                })
                // Plain names ("Barbell Squat") before their variations.
                .sorted(Comparator.comparingInt((ExerciseView e) -> e.name().length()).thenComparing(ExerciseView::name))
                .toList();
        return new FoundExercises(found.stream().limit(MAX_FOUND_EXERCISES).toList(), found.size() > MAX_FOUND_EXERCISES);
    }

    public List<NutritionDay> nutrition(User user, LocalDate from, LocalDate to) {
        List<NutritionGoal> targets = goals.findAllByUserIdOrderByEffectiveFrom(user.getId());
        return jdbc.sql("""
                        SELECT logged_on, sum(kcal_per_100g * quantity_g) / 100 AS kcal, sum(protein_per_100g * quantity_g) / 100 AS protein,
                               sum(carbs_per_100g * quantity_g) / 100 AS carbs, sum(fat_per_100g * quantity_g) / 100 AS fat
                        FROM food_log_entries WHERE user_id = :userId AND logged_on BETWEEN :from AND :to
                        GROUP BY logged_on ORDER BY logged_on
                        """)
                .param("userId", user.getId()).param("from", from).param("to", to)
                .query((rs, n) -> {
                    LocalDate day = rs.getObject("logged_on", LocalDate.class);
                    Optional<NutritionGoal> goal = targets.stream().filter(g -> !g.getEffectiveFrom().isAfter(day))
                            .reduce((earlier, later) -> later);
                    return new NutritionDay(day, whole(rs.getBigDecimal("kcal")), whole(rs.getBigDecimal("protein")),
                            whole(rs.getBigDecimal("carbs")), whole(rs.getBigDecimal("fat")),
                            goal.map(g -> new NutritionTarget(g.getKcal(), g.getProteinGrams(), g.getCarbsGrams(), g.getFatGrams()))
                                    .orElse(null));
                })
                .list();
    }

    public BodyWeights bodyWeight(User user, LocalDate from, LocalDate to) {
        WeightUnit unit = user.getWeightUnitPref();
        // A day weighed on two offline phones: the latest change counts, as on the phone.
        return new BodyWeights(unit(user), jdbc.sql("""
                        SELECT DISTINCT ON (measured_on) measured_on, weight_kg FROM body_weight_entries
                        WHERE user_id = :userId AND measured_on BETWEEN :from AND :to
                        ORDER BY measured_on, modified_at DESC, id
                        """)
                .param("userId", user.getId()).param("from", from).param("to", to)
                .query((rs, n) -> new WeightDay(rs.getObject("measured_on", LocalDate.class), unit.fromKg(rs.getBigDecimal("weight_kg"))))
                .list());
    }

    private List<Routine> allRoutines(User user) {
        return routines.findChangedSince(user.getId(), OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC));
    }

    private List<SetRow> setRows(String condition, Map<String, Object> params) {
        return jdbc.sql("""
                        SELECT s.id AS session_id, (s.started_at AT TIME ZONE :zone)::date AS day,
                               round(extract(epoch FROM s.ended_at - s.started_at) / 60)::bigint AS minutes, r.name AS routine,
                               e.id AS exercise_id, e.name AS exercise, mg.name AS muscle_group,
                               ws.weight, ws.reps, ws.rir, ws.is_warmup
                        FROM workout_sets ws
                        JOIN workout_sessions s ON s.id = ws.session_id
                        JOIN exercises e ON e.id = ws.exercise_id
                        JOIN muscle_groups mg ON mg.id = e.muscle_group_id
                        LEFT JOIN routines r ON r.id = s.routine_id
                        WHERE """ + " " + condition + """
                        ORDER BY s.started_at DESC, s.id, ws.set_number, ws.id
                        """)
                .param("zone", settings.timeZone().getId()).params(params)
                .query((rs, n) -> new SetRow(rs.getObject("session_id", UUID.class), rs.getObject("day", LocalDate.class),
                        rs.getLong("minutes"), rs.getString("routine"), rs.getObject("exercise_id", UUID.class),
                        rs.getString("exercise"), rs.getString("muscle_group"), rs.getBigDecimal("weight"), rs.getInt("reps"),
                        rs.getObject("rir", Integer.class), rs.getBoolean("is_warmup")))
                .list();
    }

    private static List<List<SetRow>> grouped(List<SetRow> rows, Function<SetRow, UUID> key) {
        return new ArrayList<>(rows.stream().collect(Collectors.groupingBy(key, LinkedHashMap::new, Collectors.toList())).values());
    }

    private static List<SetView> setViews(List<SetRow> sets, WeightUnit unit) {
        return sets.stream().map(s -> new SetView(unit.fromKg(s.weightKg()), s.reps(), s.rir(), s.warmup() ? true : null)).toList();
    }

    /** Epley, as for the personal records. */
    private static BigDecimal estimated1rm(SetRow set) {
        return set.weightKg().multiply(BigDecimal.valueOf(30L + set.reps())).divide(BigDecimal.valueOf(30), 6, RoundingMode.HALF_UP);
    }

    private static ExerciseView view(Exercise exercise) {
        ExerciseContent content = exercise.getContent();
        boolean library = content != null && content.isPresent();
        return new ExerciseView(exercise.getId(), exercise.getName(), exercise.getMuscleGroup().getName(),
                library ? content.getPrimaryMuscles() : List.of(), library ? content.getSecondaryMuscles() : List.of(),
                library ? content.getEquipment() : null, library ? content.getLevel() : null,
                library ? content.getCategory() : null, exercise.isCustom() ? true : null);
    }

    private OffsetDateTime startOf(LocalDate day) {
        return day.atStartOfDay(settings.timeZone()).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
    }

    private static int whole(BigDecimal value) {
        return value.setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private static String unit(User user) {
        return user.getWeightUnitPref().toDbValue();
    }
}
