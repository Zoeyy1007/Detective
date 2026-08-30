ALTER TABLE characters
    ADD COLUMN relationship_label VARCHAR(160);

UPDATE characters
SET relationship_label = character_type,
    character_type = 'OTHER'
WHERE character_type NOT IN ('WITNESS', 'SUSPECT', 'INVESTIGATOR_ASSISTANT', 'VICTIM', 'OTHER');

ALTER TABLE characters
    ADD CONSTRAINT characters_type_check
        CHECK (character_type IN ('WITNESS', 'SUSPECT', 'INVESTIGATOR_ASSISTANT', 'VICTIM', 'OTHER')),
    ADD CONSTRAINT characters_other_relationship_check
        CHECK (character_type <> 'OTHER' OR NULLIF(BTRIM(relationship_label), '') IS NOT NULL);

CREATE UNIQUE INDEX characters_one_victim_per_version_uk
    ON characters (story_version_id)
    WHERE character_type = 'VICTIM';

ALTER TABLE facts
    RENAME COLUMN statement TO title;

ALTER TABLE facts
    ADD COLUMN description TEXT,
    ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0;

WITH ranked AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY story_version_id ORDER BY fact_key) - 1 AS position
    FROM facts
)
UPDATE facts
SET sort_order = ranked.position
FROM ranked
WHERE facts.id = ranked.id;

CREATE TABLE fact_characters (
    fact_id UUID NOT NULL REFERENCES facts(id) ON DELETE CASCADE,
    character_id UUID NOT NULL REFERENCES characters(id) ON DELETE CASCADE,
    PRIMARY KEY (fact_id, character_id)
);

CREATE INDEX fact_characters_character_idx ON fact_characters (character_id);
