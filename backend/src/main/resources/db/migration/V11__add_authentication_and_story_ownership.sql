ALTER TABLE users
    ADD COLUMN creator_activated BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN account_enabled BOOLEAN NOT NULL DEFAULT TRUE;

INSERT INTO users (
    id, email, display_name, password_hash, roles_json,
    creator_activated, account_enabled
) VALUES (
    '00000000-0000-0000-0000-000000000001',
    'system.testing@detective.local',
    'System Testing User',
    NULL,
    '[]'::jsonb,
    TRUE,
    FALSE
)
ON CONFLICT (email) DO UPDATE SET
    display_name = EXCLUDED.display_name,
    creator_activated = TRUE;

UPDATE stories
SET created_by_user_id = '00000000-0000-0000-0000-000000000001'
WHERE created_by_user_id IS NULL;

ALTER TABLE stories
    ALTER COLUMN created_by_user_id SET NOT NULL;

UPDATE game_sessions
SET player_user_id = '00000000-0000-0000-0000-000000000001'
WHERE player_user_id IS NULL;

ALTER TABLE game_sessions
    ALTER COLUMN player_user_id SET NOT NULL;

CREATE TABLE auth_sessions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX auth_sessions_active_token_idx
    ON auth_sessions (token_hash, expires_at)
    WHERE revoked_at IS NULL;

ALTER TABLE story_versions
    DROP COLUMN ending_markdown,
    DROP COLUMN solution_markdown,
    DROP COLUMN game_instructions_markdown,
    DROP COLUMN initial_character_key;

ALTER TABLE users
    DROP COLUMN roles_json;

COMMENT ON TABLE events IS
    'Creator-authored events. event_kind distinguishes precise TIMELINE entries from date-based HISTORICAL entries.';

COMMENT ON TABLE session_events IS
    'Runtime player-session activity and discovered-event log; not creator-authored story content.';
