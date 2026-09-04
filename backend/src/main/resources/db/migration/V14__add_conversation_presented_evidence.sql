CREATE TABLE conversation_presented_evidence (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    evidence_id UUID NOT NULL REFERENCES evidence(id) ON DELETE CASCADE,
    first_presented_message_id UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT conversation_presented_evidence_uk UNIQUE (conversation_id, evidence_id)
);

CREATE INDEX conversation_presented_evidence_conversation_idx
    ON conversation_presented_evidence (conversation_id, created_at);
