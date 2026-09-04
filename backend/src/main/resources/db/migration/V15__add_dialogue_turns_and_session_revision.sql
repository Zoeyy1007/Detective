ALTER TABLE game_sessions
    ADD COLUMN context_revision BIGINT NOT NULL DEFAULT 0;

CREATE TABLE dialogue_turns (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE RESTRICT,
    player_message_id UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    character_message_id UUID REFERENCES messages(id) ON DELETE SET NULL,
    client_turn_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    expected_context_revision BIGINT NOT NULL,
    presented_evidence_key VARCHAR(180),
    retrieved_evidence_keys_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    should_compact BOOLEAN NOT NULL DEFAULT FALSE,
    total_tokens INTEGER,
    failure_code VARCHAR(80),
    failure_message TEXT,
    completed_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT dialogue_turns_session_client_uk UNIQUE (game_session_id, client_turn_id)
);

CREATE UNIQUE INDEX dialogue_turns_conversation_pending_uk
    ON dialogue_turns (conversation_id)
    WHERE status = 'PENDING';

CREATE INDEX dialogue_turns_session_created_idx
    ON dialogue_turns (game_session_id, created_at);
