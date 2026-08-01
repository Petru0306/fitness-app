CREATE TABLE exercises (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    muscle_group_id UUID NOT NULL REFERENCES muscle_groups(id),
    created_by_user_id UUID REFERENCES users(id),
    name VARCHAR(255) NOT NULL,
    is_custom BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO exercises (muscle_group_id, name, is_custom) VALUES
    ((SELECT id FROM muscle_groups WHERE name = 'chest'), 'Bench Press', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'chest'), 'Incline Dumbbell Press', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'back'), 'Deadlift', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'back'), 'Pull-Up', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'legs'), 'Squat', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'legs'), 'Leg Press', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'shoulders'), 'Overhead Press', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'biceps'), 'Barbell Curl', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'triceps'), 'Tricep Pushdown', FALSE),
    ((SELECT id FROM muscle_groups WHERE name = 'core'), 'Plank', FALSE);
