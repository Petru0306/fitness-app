package com.odyssey.fitnessapp.nutrition.scan;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Per-account daily scan counter (UTC days). Reserving is atomic, so parallel requests can't exceed the limit. */
@Component
public class MealScanQuota {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public MealScanQuota(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    MealScanQuota(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    @Transactional(readOnly = true)
    public int used(UUID userId) {
        List<Integer> rows = jdbc.queryForList(
                "SELECT scans FROM meal_scan_usage WHERE user_id = ? AND day = ?", Integer.class, userId, today());
        return rows.isEmpty() ? 0 : rows.getFirst();
    }

    /** Takes one scan from today's allowance; false when the limit is already reached. */
    @Transactional
    public boolean tryReserve(UUID userId, int limit) {
        if (limit <= 0) return false;
        List<Integer> rows = jdbc.queryForList("""
                INSERT INTO meal_scan_usage (user_id, day, scans) VALUES (?, ?, 1)
                ON CONFLICT (user_id, day) DO UPDATE SET scans = meal_scan_usage.scans + 1
                    WHERE meal_scan_usage.scans < ?
                RETURNING scans""", Integer.class, userId, today(), limit);
        return !rows.isEmpty();
    }

    /** Gives back a reserved scan that produced nothing (the model failed). */
    @Transactional
    public void release(UUID userId, LocalDate day) {
        jdbc.update("UPDATE meal_scan_usage SET scans = scans - 1 WHERE user_id = ? AND day = ? AND scans > 0", userId, day);
    }
}
