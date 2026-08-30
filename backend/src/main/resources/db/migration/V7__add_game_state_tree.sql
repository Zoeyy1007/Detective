CREATE TABLE game_states (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    state_key VARCHAR(160) NOT NULL,
    state_number INTEGER NOT NULL CHECK (state_number > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT game_states_version_key_uk UNIQUE (story_version_id, state_key),
    CONSTRAINT game_states_version_number_uk UNIQUE (story_version_id, state_number)
);

CREATE TABLE game_state_transitions (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    source_state_id UUID NOT NULL REFERENCES game_states(id) ON DELETE CASCADE,
    target_state_id UUID NOT NULL REFERENCES game_states(id) ON DELETE CASCADE,
    timeline_event_id UUID NOT NULL REFERENCES timeline_events(id) ON DELETE CASCADE,
    child_order INTEGER NOT NULL DEFAULT 0 CHECK (child_order >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT game_state_transition_not_self CHECK (source_state_id <> target_state_id),
    CONSTRAINT game_state_transition_target_uk UNIQUE (target_state_id),
    CONSTRAINT game_state_transition_source_event_uk UNIQUE (source_state_id, timeline_event_id)
);

CREATE INDEX game_state_transitions_version_idx
    ON game_state_transitions (story_version_id);

CREATE INDEX game_state_transitions_source_idx
    ON game_state_transitions (source_state_id, child_order);

CREATE TABLE game_state_evidence_unlocks (
    state_id UUID NOT NULL REFERENCES game_states(id) ON DELETE CASCADE,
    evidence_id UUID NOT NULL REFERENCES evidence(id) ON DELETE CASCADE,
    PRIMARY KEY (state_id, evidence_id)
);

CREATE INDEX game_state_evidence_unlocks_evidence_idx
    ON game_state_evidence_unlocks (evidence_id);
