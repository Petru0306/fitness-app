CREATE TABLE personal_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    exercise_id UUID NOT NULL REFERENCES exercises(id),
    record_type VARCHAR(20) NOT NULL CHECK (record_type IN ('max_weight', 'estimated_1rm', 'max_set_volume')),
    value DECIMAL(8,2) NOT NULL,
    achieved_at TIMESTAMPTZ NOT NULL,
    achieved_in_workout_set_id UUID NOT NULL REFERENCES workout_sets(id) ON DELETE CASCADE,
    UNIQUE (user_id, exercise_id, record_type)
);
