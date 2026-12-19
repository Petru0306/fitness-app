-- Stage A of the smart-training plan (specificatii-app-fitness.md, section 12).

-- What the user told the app about themselves at onboarding. One row per account, so the account's
-- id is also the profile's id: two phones filling it in offline edit the same entity (last write
-- wins) instead of creating two. Every answer is optional — the questionnaire can be skipped.
-- Injuries / areas to avoid are NOT here on purpose: they stay on the phone.
CREATE TABLE training_profiles (
    id               UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    focus            VARCHAR(20) CHECK (focus IN ('STRENGTH', 'HYPERTROPHY', 'GENERAL', 'HYBRID')),
    experience       VARCHAR(20) CHECK (experience IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    days_per_week    INTEGER CHECK (days_per_week BETWEEN 1 AND 7),
    session_minutes  INTEGER CHECK (session_minutes BETWEEN 15 AND 240),
    gym_type         VARCHAR(20) CHECK (gym_type IN ('COMMERCIAL', 'HOME', 'CROSSFIT', 'BODYWEIGHT')),
    -- Keys of exercises.equipment / primary_muscles.
    equipment        TEXT[] NOT NULL DEFAULT '{}',
    priority_muscles TEXT[] NOT NULL DEFAULT '{}',
    -- true: the app recommends a plan; false: the user builds their own.
    guided           BOOLEAN,
    sex              VARCHAR(10) CHECK (sex IN ('MALE', 'FEMALE')),
    birth_date       DATE,
    height_cm        NUMERIC(4, 1) CHECK (height_cm BETWEEN 120 AND 230),
    modified_at      TIMESTAMPTZ NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Reps in reserve: how many more reps the user felt they could do. NULL = not given; 6 = "6 or more".
ALTER TABLE workout_sets
    ADD COLUMN rir INTEGER CHECK (rir BETWEEN 0 AND 6);
