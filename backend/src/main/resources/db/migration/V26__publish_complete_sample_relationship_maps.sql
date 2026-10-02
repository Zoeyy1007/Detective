CREATE TEMP TABLE sample_version_upgrade (
    source_version_id UUID PRIMARY KEY,
    target_version_id UUID NOT NULL UNIQUE,
    story_id UUID NOT NULL
) ON COMMIT DROP;

INSERT INTO sample_version_upgrade (source_version_id, target_version_id, story_id)
SELECT DISTINCT ON (story.id)
    version.id,
    gen_random_uuid(),
    story.id
FROM stories story
JOIN story_versions version ON version.story_id = story.id
WHERE story.slug IN ('the-silent-return', 'the-meridian-echo')
  AND version.status = 'PUBLISHED'
ORDER BY story.id, version.version_number DESC;

INSERT INTO story_versions (
    id, story_id, version_number, status, intro_markdown,
    initial_public_facts_markdown, research_notes_markdown, game_instructions_markdown,
    dateline, location_label, victim_name, incident_location, incident_window,
    solution_json, manifest_json, timeline_start_date,
    setting_markdown, social_norms_markdown, world_rules_markdown, published_at
)
SELECT
    upgrade.target_version_id,
    source.story_id,
    (SELECT MAX(existing.version_number) + 1 FROM story_versions existing WHERE existing.story_id = source.story_id),
    'PUBLISHED',
    source.intro_markdown,
    source.initial_public_facts_markdown,
    source.research_notes_markdown,
    source.game_instructions_markdown,
    source.dateline,
    source.location_label,
    source.victim_name,
    source.incident_location,
    source.incident_window,
    source.solution_json,
    source.manifest_json,
    source.timeline_start_date,
    source.setting_markdown,
    source.social_norms_markdown,
    source.world_rules_markdown,
    CURRENT_TIMESTAMP
FROM sample_version_upgrade upgrade
JOIN story_versions source ON source.id = upgrade.source_version_id;

CREATE TEMP TABLE sample_id_map (
    entity_type VARCHAR(32) NOT NULL,
    source_id UUID NOT NULL,
    target_id UUID NOT NULL,
    PRIMARY KEY (entity_type, source_id)
) ON COMMIT DROP;

INSERT INTO sample_id_map
SELECT 'location', source.id, gen_random_uuid()
FROM locations source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO locations (id, story_version_id, location_key, name, description, location_type)
SELECT mapping.target_id, upgrade.target_version_id,
       source.location_key, source.name, source.description, source.location_type
FROM locations source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map mapping ON mapping.entity_type = 'location' AND mapping.source_id = source.id;

INSERT INTO sample_id_map
SELECT 'fact', source.id, gen_random_uuid()
FROM facts source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO facts (id, story_version_id, fact_key, title, description, fact_type, hidden, sort_order)
SELECT mapping.target_id, upgrade.target_version_id,
       source.fact_key, source.title, source.description, source.fact_type, source.hidden, source.sort_order
FROM facts source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map mapping ON mapping.entity_type = 'fact' AND mapping.source_id = source.id;

INSERT INTO sample_id_map
SELECT 'evidence', source.id, gen_random_uuid()
FROM evidence source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO evidence (
    id, story_version_id, evidence_key, title, description, evidence_type,
    content_markdown, file_url, initial_visible, sort_order
)
SELECT mapping.target_id, upgrade.target_version_id,
       source.evidence_key, source.title, source.description, source.evidence_type,
       source.content_markdown, source.file_url, source.initial_visible, source.sort_order
FROM evidence source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map mapping ON mapping.entity_type = 'evidence' AND mapping.source_id = source.id;

INSERT INTO sample_id_map
SELECT 'character', source.id, gen_random_uuid()
FROM characters source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO characters (
    id, story_version_id, character_key, name, initials, character_type, relationship_label,
    dialogue_available, public_description, personality, hidden_background, opening_message,
    prompt_markdown, timeline_markdown, demo_reply, sort_order, prior_statement_evidence_id
)
SELECT character_map.target_id, upgrade.target_version_id,
       source.character_key, source.name, source.initials, source.character_type, source.relationship_label,
       source.dialogue_available, source.public_description, source.personality, source.hidden_background,
       source.opening_message, source.prompt_markdown, source.timeline_markdown, source.demo_reply,
       source.sort_order, evidence_map.target_id
FROM characters source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.id
LEFT JOIN sample_id_map evidence_map
  ON evidence_map.entity_type = 'evidence' AND evidence_map.source_id = source.prior_statement_evidence_id;

INSERT INTO fact_characters (fact_id, character_id)
SELECT fact_map.target_id, character_map.target_id
FROM fact_characters source
JOIN sample_id_map fact_map ON fact_map.entity_type = 'fact' AND fact_map.source_id = source.fact_id
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.character_id;

INSERT INTO evidence_characters (evidence_id, character_id)
SELECT evidence_map.target_id, character_map.target_id
FROM evidence_characters source
JOIN sample_id_map evidence_map
  ON evidence_map.entity_type = 'evidence' AND evidence_map.source_id = source.evidence_id
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.character_id;

INSERT INTO character_facts (
    id, character_id, fact_id, knowledge_level, may_reveal, reveal_condition_json
)
SELECT gen_random_uuid(), character_map.target_id, fact_map.target_id,
       source.knowledge_level, source.may_reveal, source.reveal_condition_json
FROM character_facts source
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.character_id
JOIN sample_id_map fact_map ON fact_map.entity_type = 'fact' AND fact_map.source_id = source.fact_id;

INSERT INTO evidence_facts (id, evidence_id, fact_id, relationship_type)
SELECT gen_random_uuid(), evidence_map.target_id, fact_map.target_id, source.relationship_type
FROM evidence_facts source
JOIN sample_id_map evidence_map
  ON evidence_map.entity_type = 'evidence' AND evidence_map.source_id = source.evidence_id
JOIN sample_id_map fact_map ON fact_map.entity_type = 'fact' AND fact_map.source_id = source.fact_id;

INSERT INTO sample_id_map
SELECT 'event', source.id, gen_random_uuid()
FROM events source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO events (
    id, story_version_id, location_id, event_key, title, description, occurred_at, end_at,
    location_label, display_time, sort_order, publicly_known, event_kind, event_date, event_time
)
SELECT event_map.target_id, upgrade.target_version_id, location_map.target_id,
       source.event_key, source.title, source.description, source.occurred_at, source.end_at,
       source.location_label, source.display_time, source.sort_order, source.publicly_known,
       source.event_kind, source.event_date, source.event_time
FROM events source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map event_map ON event_map.entity_type = 'event' AND event_map.source_id = source.id
LEFT JOIN sample_id_map location_map
  ON location_map.entity_type = 'location' AND location_map.source_id = source.location_id;

INSERT INTO event_characters (event_id, character_id)
SELECT event_map.target_id, character_map.target_id
FROM event_characters source
JOIN sample_id_map event_map ON event_map.entity_type = 'event' AND event_map.source_id = source.event_id
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.character_id;

INSERT INTO event_character_knowledge (
    id, event_id, character_id, concealed, cover_story, reveal_condition_json
)
SELECT gen_random_uuid(), event_map.target_id, character_map.target_id,
       source.concealed, source.cover_story, source.reveal_condition_json
FROM event_character_knowledge source
JOIN sample_id_map event_map ON event_map.entity_type = 'event' AND event_map.source_id = source.event_id
JOIN sample_id_map character_map
  ON character_map.entity_type = 'character' AND character_map.source_id = source.character_id;

INSERT INTO sample_id_map
SELECT 'state', source.id, gen_random_uuid()
FROM game_states source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO game_states (id, story_version_id, state_key, state_number)
SELECT state_map.target_id, upgrade.target_version_id, source.state_key, source.state_number
FROM game_states source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map state_map ON state_map.entity_type = 'state' AND state_map.source_id = source.id;

INSERT INTO game_state_evidence_unlocks (state_id, evidence_id)
SELECT state_map.target_id, evidence_map.target_id
FROM game_state_evidence_unlocks source
JOIN sample_id_map state_map ON state_map.entity_type = 'state' AND state_map.source_id = source.state_id
JOIN sample_id_map evidence_map
  ON evidence_map.entity_type = 'evidence' AND evidence_map.source_id = source.evidence_id;

INSERT INTO game_state_transitions (
    id, story_version_id, source_state_id, target_state_id, event_id, child_order
)
SELECT gen_random_uuid(), upgrade.target_version_id,
       source_state_map.target_id, target_state_map.target_id, event_map.target_id, source.child_order
FROM game_state_transitions source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map source_state_map
  ON source_state_map.entity_type = 'state' AND source_state_map.source_id = source.source_state_id
JOIN sample_id_map target_state_map
  ON target_state_map.entity_type = 'state' AND target_state_map.source_id = source.target_state_id
JOIN sample_id_map event_map ON event_map.entity_type = 'event' AND event_map.source_id = source.event_id;

INSERT INTO sample_id_map
SELECT 'rule', source.id, gen_random_uuid()
FROM rules source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id;

INSERT INTO rules (id, story_version_id, rule_key, name, condition_json, enabled, evaluation_order)
SELECT rule_map.target_id, upgrade.target_version_id,
       source.rule_key, source.name, source.condition_json, source.enabled, source.evaluation_order
FROM rules source
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source.story_version_id
JOIN sample_id_map rule_map ON rule_map.entity_type = 'rule' AND rule_map.source_id = source.id;

INSERT INTO rule_actions (
    id, rule_id, action_order, action_type, target_type, target_id, configuration_json
)
SELECT gen_random_uuid(), rule_map.target_id, source.action_order, source.action_type, source.target_type,
       COALESCE(target_map.target_id, source.target_id), source.configuration_json
FROM rule_actions source
JOIN sample_id_map rule_map ON rule_map.entity_type = 'rule' AND rule_map.source_id = source.rule_id
LEFT JOIN sample_id_map target_map ON target_map.source_id = source.target_id;

INSERT INTO character_relationships (
    id, story_version_id, knower_character_id, known_character_id,
    knows, relationship_label, view_of_character
)
SELECT
    gen_random_uuid(),
    upgrade.target_version_id,
    target_knower.id,
    target_known.id,
    COALESCE(source_relationship.knows,
        POSITION(LOWER(SPLIT_PART(source_known.name, ' ', 1)) IN LOWER(CONCAT_WS(
            ' ', source_knower.prompt_markdown, source_knower.timeline_markdown
        ))) > 0),
    source_relationship.relationship_label,
    source_relationship.view_of_character
FROM sample_version_upgrade upgrade
JOIN characters source_knower ON source_knower.story_version_id = upgrade.source_version_id
JOIN characters source_known
  ON source_known.story_version_id = upgrade.source_version_id AND source_known.id <> source_knower.id
JOIN characters target_knower
  ON target_knower.story_version_id = upgrade.target_version_id
 AND target_knower.character_key = source_knower.character_key
JOIN characters target_known
  ON target_known.story_version_id = upgrade.target_version_id
 AND target_known.character_key = source_known.character_key
LEFT JOIN character_relationships source_relationship
  ON source_relationship.story_version_id = upgrade.source_version_id
 AND source_relationship.knower_character_id = source_knower.id
 AND source_relationship.known_character_id = source_known.id;

INSERT INTO relationship_fact_links (id, relationship_id, fact_id)
SELECT gen_random_uuid(), target_relationship.id, fact_map.target_id
FROM relationship_fact_links source_link
JOIN character_relationships source_relationship ON source_relationship.id = source_link.relationship_id
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source_relationship.story_version_id
JOIN characters source_knower ON source_knower.id = source_relationship.knower_character_id
JOIN characters source_known ON source_known.id = source_relationship.known_character_id
JOIN characters target_knower
  ON target_knower.story_version_id = upgrade.target_version_id
 AND target_knower.character_key = source_knower.character_key
JOIN characters target_known
  ON target_known.story_version_id = upgrade.target_version_id
 AND target_known.character_key = source_known.character_key
JOIN character_relationships target_relationship
  ON target_relationship.story_version_id = upgrade.target_version_id
 AND target_relationship.knower_character_id = target_knower.id
 AND target_relationship.known_character_id = target_known.id
JOIN sample_id_map fact_map ON fact_map.entity_type = 'fact' AND fact_map.source_id = source_link.fact_id;

INSERT INTO relationship_event_links (id, relationship_id, event_id, interpretation)
SELECT gen_random_uuid(), target_relationship.id, event_map.target_id, source_link.interpretation
FROM relationship_event_links source_link
JOIN character_relationships source_relationship ON source_relationship.id = source_link.relationship_id
JOIN sample_version_upgrade upgrade ON upgrade.source_version_id = source_relationship.story_version_id
JOIN characters source_knower ON source_knower.id = source_relationship.knower_character_id
JOIN characters source_known ON source_known.id = source_relationship.known_character_id
JOIN characters target_knower
  ON target_knower.story_version_id = upgrade.target_version_id
 AND target_knower.character_key = source_knower.character_key
JOIN characters target_known
  ON target_known.story_version_id = upgrade.target_version_id
 AND target_known.character_key = source_known.character_key
JOIN character_relationships target_relationship
  ON target_relationship.story_version_id = upgrade.target_version_id
 AND target_relationship.knower_character_id = target_knower.id
 AND target_relationship.known_character_id = target_known.id
JOIN sample_id_map event_map ON event_map.entity_type = 'event' AND event_map.source_id = source_link.event_id;
