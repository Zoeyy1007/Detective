ALTER TABLE users
    ALTER COLUMN email DROP NOT NULL,
    ADD COLUMN account_type VARCHAR(24) NOT NULL DEFAULT 'REGISTERED',
    ADD CONSTRAINT users_account_type_ck CHECK (account_type IN ('GUEST', 'REGISTERED'));

CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX password_reset_tokens_active_idx
    ON password_reset_tokens (token_hash, expires_at)
    WHERE used_at IS NULL;
