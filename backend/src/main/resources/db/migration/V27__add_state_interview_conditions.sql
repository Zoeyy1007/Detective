ALTER TABLE game_state_transitions
    ALTER COLUMN event_id DROP NOT NULL,
    ADD COLUMN asked_character_id UUID REFERENCES characters(id) ON DELETE CASCADE,
    ADD COLUMN asked_about_keyword VARCHAR(500);

ALTER TABLE game_state_transitions
    ADD CONSTRAINT game_state_transition_condition_ck CHECK (
        event_id IS NOT NULL
        OR (asked_character_id IS NOT NULL AND NULLIF(BTRIM(asked_about_keyword), '') IS NOT NULL)
    ),
    ADD CONSTRAINT game_state_transition_asked_pair_ck CHECK (
        (asked_character_id IS NULL) = (asked_about_keyword IS NULL)
    ),
    ADD CONSTRAINT game_state_transition_asked_keyword_ck CHECK (
        asked_about_keyword IS NULL OR NULLIF(BTRIM(asked_about_keyword), '') IS NOT NULL
    );
