ALTER TABLE character_relationships
    ADD COLUMN knows BOOLEAN;

UPDATE character_relationships
SET knows = TRUE;

ALTER TABLE character_relationships
    ALTER COLUMN knows SET DEFAULT FALSE,
    ALTER COLUMN knows SET NOT NULL;

CREATE TABLE relationship_fact_links (
    id UUID PRIMARY KEY,
    relationship_id UUID NOT NULL REFERENCES character_relationships(id) ON DELETE CASCADE,
    fact_id UUID NOT NULL REFERENCES facts(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT relationship_fact_links_pair_uk UNIQUE (relationship_id, fact_id)
);
