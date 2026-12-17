CREATE TABLE IF NOT EXISTS step_entries (
    entry_date DATE PRIMARY KEY,
    steps INTEGER NOT NULL CHECK (steps >= 0)
);

ALTER TABLE step_entries
    ALTER COLUMN steps DROP NOT NULL,
    ADD COLUMN IF NOT EXISTS sleep_minutes INTEGER CHECK (sleep_minutes BETWEEN 0 AND 1440),
    ADD COLUMN IF NOT EXISTS water_ml INTEGER CHECK (water_ml >= 0),
    ADD COLUMN IF NOT EXISTS weight_lb NUMERIC CHECK (weight_lb > 0),
    ADD COLUMN IF NOT EXISTS resting_bpm INTEGER CHECK (resting_bpm > 0);

CREATE TABLE IF NOT EXISTS ai_daily_usage (
    usage_date DATE PRIMARY KEY,
    request_count INTEGER NOT NULL
);
    