-- rest_seconds: rest after this exercise's sets, consumed by the client-side rest timer.
-- superset_group: exercises in the same routine sharing a non-null value form a superset /
-- circuit (performed back-to-back without rest; the rest timer runs after the last member).
-- Group contiguity (members adjacent by order_index, at least 2 members) is enforced in the
-- Routine aggregate, since it is a cross-row invariant.
ALTER TABLE routine_exercises
    ADD COLUMN rest_seconds INT NOT NULL DEFAULT 90
        CONSTRAINT routine_exercises_rest_seconds_check CHECK (rest_seconds BETWEEN 0 AND 3600),
    ADD COLUMN superset_group INT
        CONSTRAINT routine_exercises_superset_group_check CHECK (superset_group > 0);
