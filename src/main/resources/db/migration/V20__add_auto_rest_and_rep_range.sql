-- Smarter routine targets (see specificatii-app-fitness.md, "Antrenament inteligent").
--
-- rest_seconds NULL = automatic: the phone sizes the rest after each set from the exercise
-- (compound / isolation / heavy lower-body lift...) and the set just done (reps, warm-up).
-- A number is still a fixed rest chosen by the user.
--
-- target_reps_min: with target_reps, the rep range of double progression (e.g. 8-12): reps go up
-- inside the range at the same weight; the weight goes up once every set reaches the top.
-- NULL = a single target (min = max = target_reps), the previous behaviour.
ALTER TABLE routine_exercises
    ALTER COLUMN rest_seconds DROP NOT NULL,
    ALTER COLUMN rest_seconds DROP DEFAULT,
    ADD COLUMN target_reps_min INT,
    ADD CONSTRAINT routine_exercises_target_reps_min_check
        CHECK (target_reps_min IS NULL OR (target_reps_min >= 1 AND target_reps_min <= target_reps));

-- 90 s was the default every routine exercise got without the user choosing it (no other value
-- exists in any routine as of this migration): those become automatic. Their routines are touched
-- so phones receive the change on their next pull.
WITH changed AS (
    UPDATE routine_exercises SET rest_seconds = NULL WHERE rest_seconds = 90 RETURNING routine_id
)
UPDATE routines SET updated_at = now() WHERE id IN (SELECT routine_id FROM changed);
