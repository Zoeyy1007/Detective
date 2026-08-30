ALTER TABLE story_versions
    ADD COLUMN timeline_start_date DATE;

ALTER TABLE timeline_events
    ADD COLUMN end_at TIMESTAMPTZ,
    ADD COLUMN location_label VARCHAR(240);

ALTER TABLE timeline_events
    ADD CONSTRAINT timeline_events_minimum_duration_ck
    CHECK (
        occurred_at IS NULL
        OR end_at IS NULL
        OR end_at >= occurred_at + INTERVAL '1 minute'
    );
