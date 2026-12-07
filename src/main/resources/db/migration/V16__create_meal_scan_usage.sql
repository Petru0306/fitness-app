-- Stage 4: AI meal photo scan. Each scan calls a paid vision model, so every account has a
-- daily limit (app.meal-scan.daily-limit). One row per user and UTC day; the photos themselves
-- are never stored.
CREATE TABLE meal_scan_usage (
    user_id UUID    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day     DATE    NOT NULL,
    scans   INTEGER NOT NULL CHECK (scans >= 0),
    PRIMARY KEY (user_id, day)
);
