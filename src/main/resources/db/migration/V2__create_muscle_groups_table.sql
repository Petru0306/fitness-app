CREATE TABLE muscle_groups (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(50) NOT NULL UNIQUE
);

INSERT INTO muscle_groups (name) VALUES
    ('chest'), ('back'), ('shoulders'), ('legs'),
    ('biceps'), ('triceps'), ('core'), ('glutes'),
    ('calves'), ('forearms');
