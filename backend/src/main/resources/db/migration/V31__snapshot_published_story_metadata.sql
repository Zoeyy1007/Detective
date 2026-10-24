ALTER TABLE story_versions
    ADD COLUMN published_title VARCHAR(240),
    ADD COLUMN published_description TEXT;

-- Historical titles were stored on stories. Preserve the best available value;
-- future publications snapshot their own title and description independently.
UPDATE story_versions version
SET published_title = story.title,
    published_description = story.description
FROM stories story
WHERE version.story_id = story.id AND version.status IN ('PUBLISHED', 'ARCHIVED');
