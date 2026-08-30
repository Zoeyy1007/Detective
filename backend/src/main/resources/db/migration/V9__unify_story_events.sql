ALTER TABLE timeline_events RENAME TO events;
ALTER TABLE timeline_event_characters RENAME TO event_characters;
ALTER TABLE event_characters RENAME COLUMN timeline_event_id TO event_id;
ALTER TABLE game_state_transitions RENAME COLUMN timeline_event_id TO event_id;

ALTER TABLE events
    ADD COLUMN event_kind VARCHAR(20) NOT NULL DEFAULT 'TIMELINE',
    ADD COLUMN event_date DATE,
    ADD COLUMN event_time TIME;

ALTER TABLE events
    ADD CONSTRAINT events_kind_ck CHECK (event_kind IN ('TIMELINE', 'HISTORICAL')),
    ADD CONSTRAINT events_kind_fields_ck CHECK (
        (event_kind = 'TIMELINE' AND event_date IS NULL AND event_time IS NULL)
        OR
        (event_kind = 'HISTORICAL' AND event_date IS NOT NULL AND occurred_at IS NULL AND end_at IS NULL)
    );

ALTER INDEX timeline_events_story_version_idx RENAME TO events_story_version_idx;
ALTER INDEX timeline_event_characters_character_idx RENAME TO event_characters_character_idx;

CREATE INDEX events_historical_date_idx
    ON events (story_version_id, event_date, event_time)
    WHERE event_kind = 'HISTORICAL';
