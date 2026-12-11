-- AI help with the daily nutrition targets: the questionnaire is calculated by formulas on the
-- server, and only an optional free-text description goes to a paid model. One row per user and
-- UTC day counts those requests (app.goal-coach.daily-limit); the answers are never stored.
CREATE TABLE goal_coach_usage (
    user_id  UUID    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day      DATE    NOT NULL,
    requests INTEGER NOT NULL CHECK (requests >= 0),
    PRIMARY KEY (user_id, day)
);
