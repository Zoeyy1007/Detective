ALTER TABLE event_character_knowledge
    ADD COLUMN reveal_condition_json JSONB NOT NULL DEFAULT '{}'::jsonb;
