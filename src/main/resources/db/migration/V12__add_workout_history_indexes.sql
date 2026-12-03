-- Per-exercise history ("last time you did this exercise"), progression suggestions and
-- personal record recomputation all look up sets by exercise and sessions by user + date.
CREATE INDEX idx_workout_sets_exercise_id ON workout_sets (exercise_id);
CREATE INDEX idx_workout_sessions_user_started_at ON workout_sessions (user_id, started_at DESC);
