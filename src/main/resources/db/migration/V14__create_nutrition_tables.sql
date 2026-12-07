-- Stage 2: nutrition and body weight (see specificatii-app-fitness.md, sections 4 and 7).
--
-- Nutrient values are per 100 g (per 100 ml for drinks, as Open Food Facts reports them),
-- with 2 decimals. Food log entries copy the food's values when logged, so later edits to a
-- food (or a refreshed Open Food Facts product) never rewrite past days.

-- Two kinds of food:
--  * 'off'    a product from Open Food Facts, cached by the server when it shows up in a search.
--             Shared by all users, identified by its barcode, never synced to clients as such.
--  * 'custom' a food a user created; owned, synced like custom exercises.
CREATE TABLE foods (
    id                 UUID PRIMARY KEY,
    source             VARCHAR(10)  NOT NULL CHECK (source IN ('off', 'custom')),
    barcode            VARCHAR(32),
    created_by_user_id UUID REFERENCES users (id) ON DELETE CASCADE,
    name               VARCHAR(255) NOT NULL,
    brand              VARCHAR(255),
    kcal_per_100g      NUMERIC(6, 2) NOT NULL CHECK (kcal_per_100g BETWEEN 0 AND 1000),
    protein_per_100g   NUMERIC(5, 2) NOT NULL CHECK (protein_per_100g BETWEEN 0 AND 100),
    carbs_per_100g     NUMERIC(5, 2) NOT NULL CHECK (carbs_per_100g BETWEEN 0 AND 100),
    fat_per_100g       NUMERIC(5, 2) NOT NULL CHECK (fat_per_100g BETWEEN 0 AND 100),
    serving_grams      NUMERIC(7, 2) CHECK (serving_grams > 0 AND serving_grams <= 5000),
    serving_label      VARCHAR(100),
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT foods_owner_matches_source CHECK ((source = 'custom') = (created_by_user_id IS NOT NULL)),
    CONSTRAINT foods_barcode_matches_source CHECK ((source = 'off') = (barcode IS NOT NULL))
);

CREATE UNIQUE INDEX foods_off_barcode_key ON foods (barcode) WHERE source = 'off';
CREATE INDEX idx_foods_owner_updated_at ON foods (created_by_user_id, updated_at) WHERE source = 'custom';

CREATE TABLE food_log_entries (
    id               UUID PRIMARY KEY,
    user_id          UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    logged_on        DATE         NOT NULL, -- the user's local calendar day
    meal             VARCHAR(10)  NOT NULL CHECK (meal IN ('breakfast', 'lunch', 'dinner', 'snack')),
    -- Where the values came from; the entry stays valid (snapshot below) if the food is deleted.
    food_id          UUID REFERENCES foods (id) ON DELETE SET NULL,
    food_name        VARCHAR(255) NOT NULL,
    food_brand       VARCHAR(255),
    quantity_g       NUMERIC(7, 2) NOT NULL CHECK (quantity_g > 0 AND quantity_g <= 5000),
    kcal_per_100g    NUMERIC(6, 2) NOT NULL CHECK (kcal_per_100g BETWEEN 0 AND 1000),
    protein_per_100g NUMERIC(5, 2) NOT NULL CHECK (protein_per_100g BETWEEN 0 AND 100),
    carbs_per_100g   NUMERIC(5, 2) NOT NULL CHECK (carbs_per_100g BETWEEN 0 AND 100),
    fat_per_100g     NUMERIC(5, 2) NOT NULL CHECK (fat_per_100g BETWEEN 0 AND 100),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_food_log_entries_user_logged_on ON food_log_entries (user_id, logged_on);
CREATE INDEX idx_food_log_entries_user_updated_at ON food_log_entries (user_id, updated_at);
CREATE INDEX idx_food_log_entries_food ON food_log_entries (food_id);

-- Kg with 3 decimals, like workout weights, so values entered in lbs round-trip exactly (see V11).
-- Not unique per day: two offline devices may both log a day; clients show the latest change.
CREATE TABLE body_weight_entries (
    id          UUID PRIMARY KEY,
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    measured_on DATE         NOT NULL, -- the user's local calendar day
    weight_kg   NUMERIC(6, 3) NOT NULL CHECK (weight_kg BETWEEN 20 AND 500),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_body_weight_entries_user_measured_on ON body_weight_entries (user_id, measured_on);
CREATE INDEX idx_body_weight_entries_user_updated_at ON body_weight_entries (user_id, updated_at);

-- Daily calorie/macro targets. A new goal applies from its date on; earlier days keep the goal
-- that was in force then. Set online through the REST API; every pull carries the full list.
CREATE TABLE nutrition_goals (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    effective_from DATE        NOT NULL,
    kcal           INTEGER     NOT NULL CHECK (kcal BETWEEN 500 AND 10000),
    protein_g      INTEGER     NOT NULL CHECK (protein_g BETWEEN 0 AND 1000),
    carbs_g        INTEGER     NOT NULL CHECK (carbs_g BETWEEN 0 AND 1000),
    fat_g          INTEGER     NOT NULL CHECK (fat_g BETWEEN 0 AND 1000),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, effective_from)
);

ALTER TABLE sync_tombstones
    DROP CONSTRAINT sync_tombstones_entity_type_check,
    ADD CONSTRAINT sync_tombstones_entity_type_check
        CHECK (entity_type IN ('exercise', 'routine', 'session', 'food', 'food_entry', 'body_weight'));
