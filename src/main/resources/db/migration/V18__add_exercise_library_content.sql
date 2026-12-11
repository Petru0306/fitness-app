-- How-to content for the predefined exercise library: what the exercise works, what it needs,
-- the steps, and the photos of its start and end positions (animated on the phone).
--
-- Curated reference data, written only by migrations (V19 seeds it from free-exercise-db, public
-- domain); custom exercises leave it empty. Keys (equipment, level, muscles...) are English
-- identifiers translated on the phone, like the predefined measurement types.
--
-- The photos are not stored here: media_frames / media_thumbnail are paths relative to the
-- exercise media directory (EXERCISE_MEDIA_DIR), served at /api/exercise-media/{path}.

-- Neck exercises (isometrics, plate resistance, stretches) belong to none of the existing groups.
INSERT INTO muscle_groups (name) VALUES ('neck');

ALTER TABLE exercises
    ADD COLUMN source            VARCHAR(30),
    ADD COLUMN external_id       VARCHAR(100),
    ADD COLUMN equipment         VARCHAR(30),
    ADD COLUMN level             VARCHAR(20),
    ADD COLUMN category          VARCHAR(30),
    ADD COLUMN mechanic          VARCHAR(20),
    ADD COLUMN force_type        VARCHAR(20),
    ADD COLUMN primary_muscles   TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN secondary_muscles TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN instructions      TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN media_frames      TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN media_thumbnail   VARCHAR(255),
    -- Where a library exercise came from, so a later import can match rows instead of duplicating them.
    ADD CONSTRAINT exercises_source_external_id_key UNIQUE (source, external_id),
    ADD CONSTRAINT exercises_source_pair_check CHECK ((source IS NULL) = (external_id IS NULL)),
    ADD CONSTRAINT exercises_library_not_custom_check CHECK (source IS NULL OR NOT is_custom),
    ADD CONSTRAINT exercises_level_check CHECK (level IN ('beginner', 'intermediate', 'expert')),
    ADD CONSTRAINT exercises_mechanic_check CHECK (mechanic IN ('compound', 'isolation')),
    ADD CONSTRAINT exercises_force_type_check CHECK (force_type IN ('push', 'pull', 'static'));

-- Library and custom exercises together: names are looked up case-insensitively when matching.
CREATE INDEX idx_exercises_predefined_name ON exercises (lower(name)) WHERE created_by_user_id IS NULL;
