-- Offline-first sync (see specificatii-app-fitness.md, section 7).
--
-- modified_at: when the entity was last changed, as reported by the device that changed it
--              (client clock). Used for last-write-wins conflict resolution.
-- updated_at:  when the server last wrote the row (server clock). Used as the incremental
--              pull cursor ("what changed since X"), so it never depends on device clocks.
ALTER TABLE exercises
    ADD COLUMN modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN updated_at  TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE routines
    ADD COLUMN modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN updated_at  TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE workout_sessions
    ADD COLUMN modified_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN updated_at  TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX idx_exercises_updated_at ON exercises (updated_at);
CREATE INDEX idx_routines_user_updated_at ON routines (user_id, updated_at);
CREATE INDEX idx_workout_sessions_user_updated_at ON workout_sessions (user_id, updated_at);

-- Deleted rows are still hard-deleted (FKs and cascades keep working unchanged); this table
-- remembers that they existed, so other devices learn about the deletion on their next pull,
-- and so a stale offline edit cannot resurrect something deleted after it was made.
CREATE TABLE sync_tombstones (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    entity_type VARCHAR(20) NOT NULL CHECK (entity_type IN ('exercise', 'routine', 'session')),
    entity_id   UUID NOT NULL,
    deleted_at  TIMESTAMPTZ NOT NULL,              -- client clock, compared with modified_at
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(), -- server clock, pull cursor
    UNIQUE (user_id, entity_type, entity_id)
);

CREATE INDEX idx_sync_tombstones_user_recorded_at ON sync_tombstones (user_id, recorded_at);

-- Sync applies a session's sets in place by id. Renumbering sets (e.g. moving set 2 before
-- set 1) momentarily duplicates (session_id, exercise_id, set_number) mid-flush, exactly like
-- the routine_exercises case fixed in V9 — so defer the check to COMMIT here as well.
ALTER TABLE workout_sets
    DROP CONSTRAINT workout_sets_session_id_exercise_id_set_number_key,
    ADD CONSTRAINT workout_sets_session_id_exercise_id_set_number_key
        UNIQUE (session_id, exercise_id, set_number) DEFERRABLE INITIALLY DEFERRED;
