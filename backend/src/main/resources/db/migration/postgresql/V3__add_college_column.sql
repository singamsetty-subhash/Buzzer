ALTER TABLE participant_profiles
    ADD COLUMN IF NOT EXISTS college VARCHAR(180);
