-- Splits (specificatii-app-fitness.md, section 12, F2): the user's training plans. A split is an
-- ordered rotation of the user's own routines; ready-made ones are copied from a catalogue that
-- lives in the app, so everything stored here belongs to the user.
CREATE TABLE splits (
    id           UUID PRIMARY KEY,
    user_id      UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name         VARCHAR(255) NOT NULL,
    -- Key of the catalogue template it was copied from; NULL = built by the user.
    template_key VARCHAR(40),
    -- The days, in order. No foreign keys on purpose: routines are deleted and (by a newer edit
    -- from another phone) brought back independently, and readers skip ids that aren't there.
    routine_ids  UUID[] NOT NULL DEFAULT '{}',
    -- The active split is the one activated last; NULL = not active. A timestamp rather than a
    -- flag: two phones activating different splits offline can't end up with two active ones.
    activated_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    modified_at  TIMESTAMPTZ NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_splits_user_updated ON splits (user_id, updated_at);

ALTER TABLE sync_tombstones
    DROP CONSTRAINT sync_tombstones_entity_type_check,
    ADD CONSTRAINT sync_tombstones_entity_type_check
        CHECK (entity_type IN ('exercise', 'routine', 'session', 'food', 'food_entry', 'body_weight',
                               'measurement_type', 'measurement', 'photo', 'split'));
