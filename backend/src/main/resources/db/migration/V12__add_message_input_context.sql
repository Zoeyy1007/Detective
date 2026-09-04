ALTER TABLE messages
    ADD COLUMN input_context_json JSONB NOT NULL DEFAULT '{}'::jsonb;
