ALTER TABLE story_versions
    RENAME COLUMN public_facts_markdown TO initial_public_facts_markdown;

ALTER TABLE story_versions
    ADD COLUMN setting_markdown TEXT,
    ADD COLUMN social_norms_markdown TEXT,
    ADD COLUMN world_rules_markdown TEXT;
