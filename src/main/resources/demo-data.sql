INSERT INTO step_entries (
    entry_date, steps, sleep_minutes, water_ml, weight_lb, resting_bpm
)
SELECT
    DATE '2026-12-13' + day_offset,
    CASE WHEN day_offset < -6 THEN 6400 ELSE 7600 END
        + ((day_offset + 13) % 3) * 600,
    CASE WHEN day_offset < -6 THEN 385 ELSE 410 END,
    1774 + ((day_offset + 13) % 3) * 118,
    180.0 - (day_offset + 13) * 0.1,
    65 + ((day_offset + 13) % 3)
FROM generate_series(-13, 0) AS days(day_offset)
ON CONFLICT (entry_date) DO NOTHING;