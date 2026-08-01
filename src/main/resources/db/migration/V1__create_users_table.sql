CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    weight_unit_pref VARCHAR(10) NOT NULL DEFAULT 'kg' CHECK (weight_unit_pref IN ('kg', 'lbs')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
