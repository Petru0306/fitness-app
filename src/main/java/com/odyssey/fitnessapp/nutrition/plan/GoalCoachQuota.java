package com.odyssey.fitnessapp.nutrition.plan;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Per-account daily counter of goal-coach model requests (UTC days); reserving is atomic. */
@Component
public class GoalCoachQuota {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Autowired
    public GoalCoachQuota(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    GoalCoachQuota(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    @Transactional(readOnly = true)
    public int used(UUID userId) {
        List<Integer> rows = jdbc.queryForList(
                "SELECT requests FROM goal_coach_usage WHERE user_id = ? AND day = ?", Integer.class, userId, today());
        return rows.isEmpty() ? 0 : rows.getFirst();
    }

    /** Takes one request from today's allowance; false when the limit is already reached. */
    @Transactional
    public boolean tryReserve(UUID userId, int limit) {
        if (limit <= 0) return false;
        List<Integer> rows = jdbc.queryForList("""
                INSERT INTO goal_coach_usage (user_id, day, requests) VALUES (?, ?, 1)
                ON CONFLICT (user_id, day) DO UPDATE SET requests = goal_coach_usage.requests + 1
                    WHERE goal_coach_usage.requests < ?
                RETURNING requests""", Integer.class, userId, today(), limit);
        return !rows.isEmpty();
    }

    /** Gives back a reserved request that produced nothing (the model failed). */
    @Transactional
    public void release(UUID userId, LocalDate day) {
        jdbc.update("UPDATE goal_coach_usage SET requests = requests - 1 WHERE user_id = ? AND day = ? AND requests > 0",
                userId, day);
    }
}
