CREATE TABLE timeline_event_characters (
    timeline_event_id UUID NOT NULL REFERENCES timeline_events(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    PRIMARY KEY (timeline_event_id, character_id)
);

INSERT INTO timeline_event_characters (timeline_event_id, character_id)
SELECT id, character_id
FROM timeline_events
WHERE character_id IS NOT NULL;

ALTER TABLE timeline_events
    DROP COLUMN character_id;

CREATE INDEX timeline_event_characters_character_idx
    ON timeline_event_characters (character_id, timeline_event_id);
