DROP INDEX IF EXISTS dialogue_turns_conversation_pending_uk;

ALTER TABLE game_sessions
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE dialogue_turns
    ADD COLUMN processing_started_at TIMESTAMPTZ,
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN current_attempt_id UUID,
    ADD COLUMN provider_response_id VARCHAR(200);

UPDATE dialogue_turns
SET processing_started_at = created_at,
    current_attempt_id = gen_random_uuid()
WHERE processing_started_at IS NULL OR current_attempt_id IS NULL;

ALTER TABLE dialogue_turns
    ALTER COLUMN processing_started_at SET NOT NULL,
    ALTER COLUMN current_attempt_id SET NOT NULL;

CREATE UNIQUE INDEX dialogue_turns_session_pending_uk
    ON dialogue_turns (game_session_id)
    WHERE status = 'PENDING';

CREATE UNIQUE INDEX dialogue_turns_current_attempt_uk
    ON dialogue_turns (current_attempt_id);

CREATE UNIQUE INDEX dialogue_turns_provider_response_uk
    ON dialogue_turns (provider_response_id)
    WHERE provider_response_id IS NOT NULL;
