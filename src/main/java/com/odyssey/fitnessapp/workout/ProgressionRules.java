package com.odyssey.fitnessapp.workout;

import java.util.ArrayList;
import java.util.List;

/**
 * Double progression over a rep range, looking at the last few workouts of an exercise.
 *
 * <p>Ported 1:1 to the phone ({@code mobile/.../domain/Progression.kt}) with the same test cases,
 * because suggestions must work offline in the gym: <b>change both together</b>.
 *
 * <p>All weights are hundredths of the user's unit (kg or lbs), so both sides compute with the
 * same integers; {@code step} is the unit's increment (2.5 kg / 5 lbs). Rules, in order:
 * <ol>
 *   <li>No history: no weight, aim for the bottom of the range.</li>
 *   <li>Bodyweight (logged at 0): progress by reps.</li>
 *   <li>Every target set reached the top of the range:
 *     <ul>
 *       <li>if the previous workout tried a heavier weight and fell short, the jump was too big:
 *           build reps at this weight first ({@link Type#BUILD_REPS});</li>
 *       <li>otherwise add weight ({@link Type#INCREASE_WEIGHT}) and restart at the bottom of the
 *           range. The jump follows how far past the range the sets went: the weight the best set's
 *           estimated 1RM (Epley) allows for the bottom of the range, in whole increments, at least
 *           one, at most +10% (one increment only if a heavier attempt recently failed).</li>
 *     </ul></li>
 *   <li>Not reached, but stuck at this weight: no new best (total reps) for
 *       {@value #DELOAD_AFTER} workouts → {@link Type#DELOAD} (about -10%, top of the range);
 *       for {@value #PLATEAU_AFTER} → {@link Type#PLATEAU}: one more rep, said explicitly.</li>
 *   <li>Reps in reserve, where given, correct the above (without them nothing changes): every set
 *       inside the range with {@value #EASY_RIR}+ left → add weight without waiting for the top;
 *       every set under the range with at most {@value #HARD_RIR} left → {@link Type#LOWER_WEIGHT};
 *       and a rated set's jump counts the reps it had left, minus {@value #RESERVE} to keep.</li>
 *   <li>Otherwise {@link Type#HOLD_WEIGHT}: same weight, one more rep than the weakest set
 *       (up to the top of the range).</li>
 * </ol>
 */
public final class ProgressionRules {

    /** Workouts looked at, newest first. */
    public static final int LOOKBACK = 6;
    /** Workouts after the best one at the same weight without beating it. */
    static final int PLATEAU_AFTER = 2;
    static final int DELOAD_AFTER = 4;
    /** This many reps left on every set: too light. */
    static final int EASY_RIR = 4;
    /** At most this many left on every set, all under the range: too heavy. */
    static final int HARD_RIR = 1;
    /** Reps to keep in reserve after a jump measured by RIR. */
    static final int RESERVE = 2;
    /** Estimates further from failure are guesses: more than this counts as this. */
    static final int MAX_COUNTED_RIR = 4;

    public enum Type {
        /** Never performed: no weight suggestion, aim for the bottom of the range. */
        NO_HISTORY,
        /** Every set reached the top of the range: more weight, back to the bottom of the range. */
        INCREASE_WEIGHT,
        /** Bodyweight exercise at the top of the range: one more rep than the weakest set. */
        INCREASE_REPS,
        /** A heavier attempt just fell short: more reps at this weight before trying again. */
        BUILD_REPS,
        /** Inside the range: same weight, one more rep than the weakest set. */
        HOLD_WEIGHT,
        /** Several workouts at this weight without a new best: one more rep, explicitly. */
        PLATEAU,
        /** Stuck for long: about 10% less, aiming for the top of the range, to build back up. */
        DELOAD,
        /** Every set under the range, close to failure: less weight, back inside the range. */
        LOWER_WEIGHT
    }

    /** A completed working set: weight in hundredths of the user's unit; {@code rir} null = not given. */
    public record Set(long weight, int reps, Integer rir) {
        public Set(long weight, int reps) {
            this(weight, reps, null);
        }
    }

    /**
     * {@code weight} in hundredths of the user's unit (null for NO_HISTORY);
     * {@code sessionsAtWeight}: consecutive latest workouts at the current weight.
     */
    public record Suggestion(Type type, Long weight, int reps, int sessionsAtWeight) {
    }

    private ProgressionRules() {
    }

    /**
     * @param sessions working sets of the latest workouts (newest first, each non-empty), up to {@link #LOOKBACK}
     * @param repsMin  bottom of the rep range (= repsMax for a single target)
     * @param step     load increment, hundredths of the user's unit
     */
    public static Suggestion suggest(List<List<Set>> sessions, int targetSets, int repsMin, int repsMax, long step) {
        if (repsMin < 1 || repsMin > repsMax) {
            throw new IllegalArgumentException("Invalid rep range " + repsMin + "-" + repsMax);
        }
        List<List<Set>> history = sessions.stream().filter(s -> !s.isEmpty()).limit(LOOKBACK).toList();
        if (history.isEmpty()) {
            return new Suggestion(Type.NO_HISTORY, null, repsMin, 0);
        }

        List<Set> last = history.getFirst();
        long weight = top(last);
        int weakest = weakest(last);
        boolean reachedTop = last.size() >= targetSets && weakest >= repsMax;
        List<List<Set>> atWeight = new ArrayList<>();
        for (List<Set> session : history) {
            if (top(session) != weight) break;
            atWeight.add(session);
        }
        int sessionsAtWeight = atWeight.size();

        if (weight == 0) {
            return reachedTop
                    ? new Suggestion(Type.INCREASE_REPS, 0L, weakest + 1, sessionsAtWeight)
                    : new Suggestion(Type.HOLD_WEIGHT, 0L, Math.min(repsMax, weakest + 1), sessionsAtWeight);
        }

        boolean tooEasy = last.size() >= targetSets && weakest >= repsMin
                && last.stream().allMatch(s -> s.rir() != null && s.rir() >= EASY_RIR);
        if (reachedTop || tooEasy) {
            if (history.size() > 1 && top(history.get(1)) > weight && fellShort(history.get(1), targetSets, repsMin)) {
                return new Suggestion(Type.BUILD_REPS, weight, weakest + 1, sessionsAtWeight);
            }
            boolean heavierFailed = history.stream()
                    .anyMatch(s -> top(s) > weight && fellShort(s, targetSets, repsMin));
            long jumps = heavierFailed ? 1 : jumps(last, weight, repsMin, step);
            return new Suggestion(Type.INCREASE_WEIGHT, weight + jumps * step, repsMin, sessionsAtWeight);
        }

        boolean tooHeavy = last.size() > 1 && last.stream()
                .allMatch(s -> s.reps() < repsMin && s.rir() != null && s.rir() <= HARD_RIR);
        if (tooHeavy) {
            return new Suggestion(Type.LOWER_WEIGHT, lower(last, weight, repsMin, step), repsMin, sessionsAtWeight);
        }

        int sinceBest = workoutsSinceBest(atWeight);
        if (sinceBest >= DELOAD_AFTER) {
            return new Suggestion(Type.DELOAD, deload(weight, step), repsMax, sessionsAtWeight);
        }
        int nextReps = Math.min(repsMax, weakest + 1);
        if (sinceBest >= PLATEAU_AFTER) {
            return new Suggestion(Type.PLATEAU, weight, nextReps, sessionsAtWeight);
        }
        return new Suggestion(Type.HOLD_WEIGHT, weight, nextReps, sessionsAtWeight);
    }

    /**
     * Whole increments up to what the best set's estimated 1RM allows at {@code repsMin}:
     * Epley 1RM = w (30 + r) / 30, so the weight for n reps is w (30 + r) / (30 + n). At least one
     * increment, at most 10% of the current weight.
     */
    private static long jumps(List<Set> sets, long weight, int repsMin, long step) {
        long byStrength = sets.stream().mapToLong(s -> {
            long goal = 30 + repsMin + (s.rir() == null ? 0 : RESERVE);
            long room = s.weight() * (30 + s.reps() + counted(s)) - weight * goal;
            return room <= 0 ? 0 : room / (step * goal);
        }).max().orElseThrow();
        long cap = Math.max(1, weight / (10 * step));
        return Math.max(1, Math.min(byStrength, cap));
    }

    /** What the best set allows at the bottom of the range with some reserve: 1 increment to about 10% less. */
    private static long lower(List<Set> sets, long weight, int repsMin, long step) {
        long allowed = sets.stream()
                .mapToLong(s -> s.weight() * (30 + s.reps() + counted(s)) / (30 + repsMin + RESERVE) / step * step)
                .max().orElseThrow();
        return Math.max(deload(weight, step), Math.max(0, Math.min(allowed, weight - step)));
    }

    private static int counted(Set set) {
        return set.rir() == null ? 0 : Math.min(set.rir(), MAX_COUNTED_RIR);
    }

    /** About 90%, on the increment grid, at least one increment lower, never negative. */
    private static long deload(long weight, long step) {
        long rounded = (weight * 9 + 5 * step) / (10 * step) * step;
        return Math.max(0, Math.min(rounded, weight - step));
    }

    /** Newer workouts (at this weight) after the oldest one with the best total reps. */
    private static int workoutsSinceBest(List<List<Set>> atWeight) {
        int best = -1;
        int index = 0;
        for (int i = 0; i < atWeight.size(); i++) {
            int total = atWeight.get(i).stream().mapToInt(Set::reps).sum();
            if (total >= best) {
                best = total;
                index = i;
            }
        }
        return index;
    }

    private static boolean fellShort(List<Set> sets, int targetSets, int repsMin) {
        return sets.size() < targetSets || weakest(sets) < repsMin;
    }

    private static long top(List<Set> sets) {
        return sets.stream().mapToLong(Set::weight).max().orElseThrow();
    }

    private static int weakest(List<Set> sets) {
        return sets.stream().mapToInt(Set::reps).min().orElseThrow();
    }
}
