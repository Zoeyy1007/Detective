UPDATE characters
SET character_type = 'OTHER',
    relationship_label = COALESCE(NULLIF(BTRIM(relationship_label), ''), 'Investigator assistant')
WHERE character_type = 'INVESTIGATOR_ASSISTANT';

ALTER TABLE characters
    DROP CONSTRAINT characters_type_check;

ALTER TABLE characters
    ADD CONSTRAINT characters_type_check
        CHECK (character_type IN ('WITNESS', 'SUSPECT', 'VICTIM', 'OTHER'));

CREATE TABLE evidence_characters (
    evidence_id UUID NOT NULL REFERENCES evidence(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    PRIMARY KEY (evidence_id, character_id)
);

CREATE INDEX evidence_characters_character_idx ON evidence_characters (character_id);

INSERT INTO fact_characters (fact_id, character_id)
SELECT fact_id, character_id
FROM character_facts
ON CONFLICT DO NOTHING;

INSERT INTO evidence_characters (evidence_id, character_id)
SELECT prior_statement_evidence_id, id
FROM characters
WHERE prior_statement_evidence_id IS NOT NULL
ON CONFLICT DO NOTHING;
