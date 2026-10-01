CREATE TABLE character_relationships (
    id UUID PRIMARY KEY,
    story_version_id UUID NOT NULL REFERENCES story_versions(id) ON DELETE CASCADE,
    knower_character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    known_character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    relationship_label TEXT,
    view_of_character TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT character_relationships_pair_uk UNIQUE (story_version_id, knower_character_id, known_character_id),
    CONSTRAINT character_relationships_not_self_ck CHECK (knower_character_id <> known_character_id)
);

CREATE INDEX character_relationships_knower_idx
    ON character_relationships (knower_character_id, story_version_id);

CREATE TABLE relationship_event_links (
    id UUID PRIMARY KEY,
    relationship_id UUID NOT NULL REFERENCES character_relationships(id) ON DELETE CASCADE,
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    interpretation TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT relationship_event_links_pair_uk UNIQUE (relationship_id, event_id)
);
