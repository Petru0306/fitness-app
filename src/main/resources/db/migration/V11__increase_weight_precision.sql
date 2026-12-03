-- Weights are stored in kg but may be entered in lbs. With 2 decimals, a lbs value does not
-- survive the kg round-trip (225 lbs -> 102.06 kg -> 225.01 lbs). 3 decimals keeps the storage
-- error (<= 0.0005 kg ~ 0.0011 lbs) below the 2-decimal display precision, so any value entered
-- with up to 2 decimals in either unit is displayed back exactly.
ALTER TABLE workout_sets
    ALTER COLUMN weight TYPE NUMERIC(7, 3);

-- Record values: max_weight / estimated_1rm in kg, max_set_volume in kg x reps.
ALTER TABLE personal_records
    ALTER COLUMN value TYPE NUMERIC(11, 3);
