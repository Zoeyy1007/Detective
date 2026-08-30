ALTER TABLE timeline_events
    ADD COLUMN concealed_by_participants BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN cover_story TEXT;

ALTER TABLE timeline_events
    ADD CONSTRAINT timeline_events_cover_story_ck
    CHECK (
        NOT concealed_by_participants
        OR NULLIF(BTRIM(cover_story), '') IS NOT NULL
    );
