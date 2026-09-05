ALTER TABLE story_versions
    ADD COLUMN IF NOT EXISTS game_instructions_markdown TEXT;

ALTER TABLE dialogue_turns
    ADD COLUMN failure_error_id UUID;

CREATE TABLE dialogue_turn_attempts (
    id UUID PRIMARY KEY,
    dialogue_turn_id UUID NOT NULL REFERENCES dialogue_turns(id) ON DELETE CASCADE,
    attempt_id UUID NOT NULL UNIQUE,
    attempt_number INTEGER NOT NULL CHECK (attempt_number > 0),
    expected_context_revision BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    processing_started_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ,
    failure_code VARCHAR(80),
    failure_message TEXT,
    failure_error_id UUID,
    provider_response_id VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT dialogue_turn_attempts_turn_number_uk UNIQUE (dialogue_turn_id, attempt_number)
);

INSERT INTO dialogue_turn_attempts (
    id, dialogue_turn_id, attempt_id, attempt_number, expected_context_revision, status,
    processing_started_at, completed_at, failed_at, failure_code, failure_message,
    failure_error_id, provider_response_id
)
SELECT
    gen_random_uuid(), id, current_attempt_id, attempt_count, expected_context_revision, status,
    processing_started_at, completed_at, failed_at, failure_code, failure_message,
    failure_error_id, provider_response_id
FROM dialogue_turns;

CREATE UNIQUE INDEX dialogue_turns_player_message_uk
    ON dialogue_turns (player_message_id);

CREATE UNIQUE INDEX dialogue_turns_character_message_uk
    ON dialogue_turns (character_message_id)
    WHERE character_message_id IS NOT NULL;

ALTER TABLE game_sessions
    ADD COLUMN client_request_id UUID;

CREATE UNIQUE INDEX game_sessions_player_request_uk
    ON game_sessions (player_user_id, client_request_id)
    WHERE client_request_id IS NOT NULL;

CREATE TABLE processed_game_commands (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    command_id UUID NOT NULL,
    action VARCHAR(80) NOT NULL,
    character_id VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT processed_game_commands_session_command_uk UNIQUE (game_session_id, command_id)
);
