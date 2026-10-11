ALTER TABLE evidence
    ADD COLUMN category VARCHAR(20) NOT NULL DEFAULT 'RECORD',
    ADD COLUMN testimony_character_id UUID,
    ADD COLUMN discovery_configuration_json JSONB;

ALTER TABLE characters ADD CONSTRAINT characters_id_version_uk UNIQUE (id, story_version_id);
ALTER TABLE evidence ADD CONSTRAINT evidence_testimony_character_fk
    FOREIGN KEY (testimony_character_id, story_version_id) REFERENCES characters(id, story_version_id)
    ON DELETE SET NULL (testimony_character_id);

-- Explicit legacy classification; do not infer a speaker from the statement's title.
UPDATE evidence item
SET category = 'TESTIMONY'
WHERE LOWER(item.evidence_type) IN ('statement', 'statements', 'testimony')
   OR EXISTS (SELECT 1 FROM characters speaker WHERE speaker.prior_statement_evidence_id = item.id)
   OR EXISTS (
       SELECT 1 FROM story_versions version,
           LATERAL jsonb_array_elements(COALESCE(version.manifest_json -> 'evidence', '[]'::jsonb)) entry
       WHERE version.id = item.story_version_id AND entry ->> 'id' = item.evidence_key
           AND (LOWER(entry ->> 'group') IN ('statement', 'statements', 'testimony')
               OR NULLIF(entry ->> 'roleUnlock', '') IS NOT NULL)
   );

-- Only unambiguous existing associations become testimony owners.
WITH owners AS (
    SELECT item.id AS evidence_id, speaker.id AS character_id
    FROM evidence item JOIN characters speaker
        ON speaker.prior_statement_evidence_id = item.id
        AND speaker.story_version_id = item.story_version_id
    UNION
    SELECT item.id, speaker.id
    FROM evidence item JOIN story_versions version ON version.id = item.story_version_id
    CROSS JOIN LATERAL jsonb_array_elements(COALESCE(version.manifest_json -> 'evidence', '[]'::jsonb)) entry
    JOIN characters speaker ON speaker.story_version_id = item.story_version_id
        AND speaker.character_key = entry ->> 'roleUnlock'
    WHERE entry ->> 'id' = item.evidence_key
), unique_owners AS (
    SELECT evidence_id, (ARRAY_AGG(character_id))[1] AS character_id
    FROM owners GROUP BY evidence_id HAVING COUNT(*) = 1
)
UPDATE evidence item
SET testimony_character_id = owner.character_id,
    discovery_configuration_json = '{"testimony":{"unlockMode":"FIRST_SUBSTANTIVE_REPLY","disclosureCondition":null},"recordSearch":null}'::jsonb
FROM unique_owners owner
WHERE item.id = owner.evidence_id AND item.category = 'TESTIMONY' AND NOT item.initial_visible;

-- Keep authored aliases as search metadata. Existing rules continue to run until PR 7.
UPDATE evidence item
SET discovery_configuration_json = jsonb_build_object(
    'testimony', NULL,
    'recordSearch', jsonb_build_object(
        'system', 'CASE_RECORDS', 'subjects', '[]'::jsonb, 'locations', '[]'::jsonb,
        'timeHints', '[]'::jsonb, 'aliases', entry -> 'keywords', 'searchSynopsis', item.title
    )
)
FROM story_versions version,
    LATERAL jsonb_array_elements(COALESCE(version.manifest_json -> 'evidence', '[]'::jsonb)) entry
WHERE version.id = item.story_version_id AND entry ->> 'id' = item.evidence_key
    AND item.category = 'RECORD' AND NOT item.initial_visible
    AND jsonb_typeof(entry -> 'keywords') = 'array' AND entry -> 'keywords' <> '[]'::jsonb;

ALTER TABLE evidence
    ADD CONSTRAINT evidence_category_ck CHECK (category IN ('TESTIMONY', 'RECORD')),
    ADD CONSTRAINT evidence_initial_discovery_ck CHECK (
        NOT initial_visible OR (testimony_character_id IS NULL AND discovery_configuration_json IS NULL)
    ),
    ADD CONSTRAINT evidence_testimony_owner_ck CHECK (category = 'TESTIMONY' OR testimony_character_id IS NULL),
    ADD CONSTRAINT evidence_discovery_category_ck CHECK (
        discovery_configuration_json IS NULL OR COALESCE((
            jsonb_typeof(discovery_configuration_json) = 'object'
            AND CASE WHEN category = 'TESTIMONY' THEN
                jsonb_typeof(discovery_configuration_json -> 'testimony') = 'object'
                AND COALESCE(discovery_configuration_json -> 'recordSearch', 'null'::jsonb) = 'null'::jsonb
            ELSE
                jsonb_typeof(discovery_configuration_json -> 'recordSearch') = 'object'
                AND COALESCE(discovery_configuration_json -> 'testimony', 'null'::jsonb) = 'null'::jsonb
            END
        ), FALSE)
    );

CREATE INDEX evidence_testimony_character_idx ON evidence (testimony_character_id)
    WHERE testimony_character_id IS NOT NULL;
