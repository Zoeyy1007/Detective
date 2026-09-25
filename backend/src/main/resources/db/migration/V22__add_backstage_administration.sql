ALTER TABLE users
    ADD COLUMN backstage_admin BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET backstage_admin = TRUE,
    creator_activated = TRUE
WHERE lower(email) = 'system.testing@detective.local';

ALTER TABLE dialogue_turn_attempts
    ADD COLUMN provider_ms DOUBLE PRECISION,
    ADD COLUMN retrieval_ms DOUBLE PRECISION;

CREATE TABLE creator_access_audit (
    id UUID PRIMARY KEY,
    actor_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    target_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    creator_activated BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX creator_access_audit_target_time_idx
    ON creator_access_audit (target_user_id, created_at DESC);
