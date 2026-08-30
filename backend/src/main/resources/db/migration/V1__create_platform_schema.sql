CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255),
    roles_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE stories (
    id UUID PRIMARY KEY,
    slug VARCHAR(160) NOT NULL UNIQUE,
    case_number INTEGER NOT NULL,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(240) NOT NULL,
    description TEXT,
    created_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE story_versions (
    id UUID PRIMARY KEY,
    story_id UUID NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    intro_markdown TEXT,
    ending_markdown TEXT,
    solution_markdown TEXT,
    public_facts_markdown TEXT,
    research_notes_markdown TEXT,
    game_instructions_markdown TEXT,
    dateline VARCHAR(160),
    location_label VARCHAR(160),
    victim_name VARCHAR(200),
    incident_location VARCHAR(240),
    incident_window VARCHAR(160),
    initial_character_key VARCHAR(160),
    solution_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    manifest_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT story_versions_story_version_uk UNIQUE (story_id, version_number)
);

CREATE TABLE locations (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    location_key VARCHAR(160) NOT NULL,
    name VARCHAR(240) NOT NULL,
    description TEXT,
    location_type VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT locations_version_key_uk UNIQUE (story_version_id, location_key)
);

CREATE TABLE facts (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    fact_key VARCHAR(160) NOT NULL,
    statement TEXT NOT NULL,
    fact_type VARCHAR(80),
    hidden BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT facts_version_key_uk UNIQUE (story_version_id, fact_key)
);

CREATE TABLE characters (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    character_key VARCHAR(160) NOT NULL,
    name VARCHAR(240) NOT NULL,
    initials VARCHAR(16),
    character_type VARCHAR(80) NOT NULL,
    public_description TEXT,
    personality TEXT,
    hidden_background TEXT,
    opening_message TEXT,
    prompt_markdown TEXT,
    timeline_markdown TEXT,
    demo_reply TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    prior_statement_evidence_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT characters_version_key_uk UNIQUE (story_version_id, character_key)
);

CREATE TABLE timeline_events (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    character_id UUID REFERENCES characters(id) ON DELETE CASCADE,
    location_id UUID REFERENCES locations(id) ON DELETE SET NULL,
    event_key VARCHAR(160) NOT NULL,
    title VARCHAR(240) NOT NULL,
    description TEXT,
    occurred_at TIMESTAMPTZ,
    display_time VARCHAR(80),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT timeline_events_version_key_uk UNIQUE (story_version_id, event_key)
);

CREATE TABLE evidence (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    evidence_key VARCHAR(180) NOT NULL,
    title VARCHAR(280) NOT NULL,
    description TEXT,
    evidence_type VARCHAR(80),
    content_markdown TEXT,
    file_url TEXT,
    initial_visible BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT evidence_version_key_uk UNIQUE (story_version_id, evidence_key)
);

ALTER TABLE characters
    ADD CONSTRAINT characters_prior_statement_fk
    FOREIGN KEY (prior_statement_evidence_id) REFERENCES evidence(id) ON DELETE SET NULL;

CREATE TABLE character_facts (
    id UUID PRIMARY KEY,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    fact_id UUID NOT NULL REFERENCES facts(id) ON DELETE CASCADE,
    knowledge_level VARCHAR(40) NOT NULL DEFAULT 'KNOWN',
    may_reveal BOOLEAN NOT NULL DEFAULT FALSE,
    reveal_condition_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT character_facts_character_fact_uk UNIQUE (character_id, fact_id)
);

CREATE TABLE evidence_facts (
    id UUID PRIMARY KEY,
    evidence_id UUID NOT NULL REFERENCES evidence(id) ON DELETE CASCADE,
    fact_id UUID NOT NULL REFERENCES facts(id) ON DELETE CASCADE,
    relationship_type VARCHAR(40) NOT NULL DEFAULT 'SUPPORTS',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT evidence_facts_evidence_fact_uk UNIQUE (evidence_id, fact_id)
);

CREATE TABLE rules (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    rule_key VARCHAR(200) NOT NULL,
    name VARCHAR(280) NOT NULL,
    condition_json JSONB NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    evaluation_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT rules_version_key_uk UNIQUE (story_version_id, rule_key)
);

CREATE TABLE rule_actions (
    id UUID PRIMARY KEY,
    rule_id UUID NOT NULL REFERENCES rules(id) ON DELETE CASCADE,
    action_order INTEGER NOT NULL DEFAULT 0,
    action_type VARCHAR(80) NOT NULL,
    target_type VARCHAR(80),
    target_id UUID,
    configuration_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT rule_actions_rule_order_uk UNIQUE (rule_id, action_order)
);

CREATE TABLE game_sessions (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE RESTRICT,
    player_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('ACTIVE', 'SOLVED', 'ABANDONED')),
    state_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE session_facts (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    fact_id UUID NOT NULL REFERENCES facts(id) ON DELETE RESTRICT,
    source_type VARCHAR(80),
    source_key VARCHAR(200),
    discovered_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT session_facts_session_fact_uk UNIQUE (game_session_id, fact_id)
);

CREATE TABLE session_evidence (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    evidence_id UUID NOT NULL REFERENCES evidence(id) ON DELETE RESTRICT,
    source_type VARCHAR(80),
    source_key VARCHAR(200),
    discovered_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT session_evidence_session_evidence_uk UNIQUE (game_session_id, evidence_id)
);

CREATE TABLE session_events (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    event_key VARCHAR(200) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    game_session_id UUID NOT NULL REFERENCES game_sessions(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE RESTRICT,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT conversations_session_character_uk UNIQUE (game_session_id, character_id)
);

CREATE TABLE messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    message_role VARCHAR(24) NOT NULL CHECK (message_role IN ('PLAYER', 'CHARACTER', 'SYSTEM')),
    content TEXT NOT NULL,
    structured_response_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    model VARCHAR(160),
    prompt_tokens INTEGER,
    completion_tokens INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE conversation_summaries (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    covered_through_message_id UUID REFERENCES messages(id) ON DELETE SET NULL,
    summary_json JSONB NOT NULL,
    estimated_tokens INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX story_versions_story_status_idx ON story_versions (story_id, status);
CREATE INDEX characters_story_version_idx ON characters (story_version_id, sort_order);
CREATE INDEX timeline_events_story_version_idx ON timeline_events (story_version_id, sort_order);
CREATE INDEX evidence_story_version_idx ON evidence (story_version_id, sort_order);
CREATE INDEX rules_story_version_enabled_idx ON rules (story_version_id, enabled, evaluation_order);
CREATE INDEX game_sessions_story_version_idx ON game_sessions (story_version_id, status);
CREATE INDEX session_events_session_time_idx ON session_events (game_session_id, occurred_at);
CREATE INDEX messages_conversation_time_idx ON messages (conversation_id, created_at);
CREATE INDEX conversation_summaries_conversation_time_idx ON conversation_summaries (conversation_id, created_at);
