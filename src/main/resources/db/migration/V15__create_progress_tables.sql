-- Stage 3: body measurements and progress photos (see specificatii-app-fitness.md, sections 5 and 7).

-- What can be measured. Predefined types have no owner and a stable English key as name
-- (clients translate it); custom types belong to a user and are synced like custom exercises.
CREATE TABLE measurement_types (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_by_user_id UUID REFERENCES users (id) ON DELETE CASCADE,
    name               VARCHAR(100) NOT NULL,
    unit               VARCHAR(10)  NOT NULL CHECK (unit IN ('length', 'percent')),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX measurement_types_predefined_name_key ON measurement_types (name) WHERE created_by_user_id IS NULL;
CREATE INDEX idx_measurement_types_updated_at ON measurement_types (updated_at);

INSERT INTO measurement_types (name, unit) VALUES
    ('neck', 'length'),
    ('shoulders', 'length'),
    ('chest', 'length'),
    ('waist', 'length'),
    ('hips', 'length'),
    ('arm_left', 'length'),
    ('arm_right', 'length'),
    ('forearm_left', 'length'),
    ('forearm_right', 'length'),
    ('thigh_left', 'length'),
    ('thigh_right', 'length'),
    ('calf_left', 'length'),
    ('calf_right', 'length'),
    ('body_fat', 'percent');

-- Lengths in cm, body fat in %. 4 decimals: a length typed in inches with 2 decimals
-- (x 2.54 cm) is stored exactly and comes back exactly.
-- Deleting a custom type deletes its measurements; clients do the same locally when they
-- receive the type's deletion, so the entries need no tombstones of their own.
CREATE TABLE body_measurements (
    id          UUID PRIMARY KEY,
    user_id     UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type_id     UUID          NOT NULL REFERENCES measurement_types (id) ON DELETE CASCADE,
    measured_on DATE          NOT NULL, -- the user's local calendar day
    value       NUMERIC(8, 4) NOT NULL CHECK (value > 0 AND value <= 500),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_body_measurements_user_updated_at ON body_measurements (user_id, updated_at);
CREATE INDEX idx_body_measurements_user_type_day ON body_measurements (user_id, type_id, measured_on);
CREATE INDEX idx_body_measurements_type ON body_measurements (type_id);

-- Photo metadata is synced like any entity; the JPEG itself is uploaded separately
-- (PUT /api/photos/{id}/content) once the metadata exists, and stored on disk, not in the DB.
-- content_sha256 is null until the upload arrives; the content never changes afterwards.
CREATE TABLE progress_photos (
    id             UUID PRIMARY KEY,
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    taken_on       DATE        NOT NULL,
    pose           VARCHAR(10) NOT NULL CHECK (pose IN ('front', 'side', 'back', 'other')),
    content_sha256 CHAR(64),
    content_size   INTEGER CHECK (content_size > 0),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT progress_photos_content_complete CHECK ((content_sha256 IS NULL) = (content_size IS NULL))
);

CREATE INDEX idx_progress_photos_user_updated_at ON progress_photos (user_id, updated_at);

ALTER TABLE sync_tombstones
    DROP CONSTRAINT sync_tombstones_entity_type_check,
    ADD CONSTRAINT sync_tombstones_entity_type_check
        CHECK (entity_type IN ('exercise', 'routine', 'session', 'food', 'food_entry', 'body_weight',
                               'measurement_type', 'measurement', 'photo'));
