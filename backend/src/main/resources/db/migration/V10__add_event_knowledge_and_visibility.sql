ALTER TABLE events
    ADD COLUMN publicly_known BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE event_character_knowledge (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    concealed BOOLEAN NOT NULL DEFAULT FALSE,
    cover_story TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT event_character_knowledge_event_character_uk UNIQUE (event_id, character_id),
    CONSTRAINT event_character_knowledge_cover_story_ck CHECK (
        NOT concealed OR NULLIF(BTRIM(cover_story), '') IS NOT NULL
    )
);

INSERT INTO event_character_knowledge (
    id, event_id, character_id, concealed, cover_story
)
SELECT
    MD5(link.event_id::TEXT || link.character_id::TEXT)::UUID,
    link.event_id,
    link.character_id,
    event.concealed_by_participants,
    CASE WHEN event.concealed_by_participants THEN event.cover_story ELSE NULL END
FROM event_characters link
JOIN events event ON event.id = link.event_id;

CREATE INDEX event_character_knowledge_character_idx
    ON event_character_knowledge (character_id, event_id);

ALTER TABLE events
    DROP CONSTRAINT IF EXISTS timeline_events_cover_story_ck,
    DROP COLUMN concealed_by_participants,
    DROP COLUMN cover_story;
