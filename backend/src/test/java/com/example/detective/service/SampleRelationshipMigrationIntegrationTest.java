package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.support.PostgresIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class SampleRelationshipMigrationIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void publishesCompleteRelationshipMapsForBothPackagedStories() {
        for (String slug : List.of("the-silent-return", "the-meridian-echo")) {
            Integer latestVersion = jdbc.queryForObject("""
                    SELECT MAX(version.version_number)
                    FROM story_versions version
                    JOIN stories story ON story.id = version.story_id
                    WHERE story.slug = ? AND version.status = 'PUBLISHED'
                    """, Integer.class, slug);
            assertThat(latestVersion).isEqualTo(2);

            Integer characters = jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM characters character
                    JOIN story_versions version ON version.id = character.story_version_id
                    JOIN stories story ON story.id = version.story_id
                    WHERE story.slug = ? AND version.version_number = ?
                    """, Integer.class, slug, latestVersion);
            Integer relationships = jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM character_relationships relationship
                    JOIN story_versions version ON version.id = relationship.story_version_id
                    JOIN stories story ON story.id = version.story_id
                    WHERE story.slug = ? AND version.version_number = ?
                    """, Integer.class, slug, latestVersion);
            Integer knownRelationships = jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM character_relationships relationship
                    JOIN story_versions version ON version.id = relationship.story_version_id
                    JOIN stories story ON story.id = version.story_id
                    WHERE story.slug = ? AND version.version_number = ? AND relationship.knows
                    """, Integer.class, slug, latestVersion);

            assertThat(relationships).isEqualTo(characters * (characters - 1));
            assertThat(knownRelationships).isPositive().isLessThan(relationships);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM character_relationships relationship
                    WHERE relationship.story_version_id = (
                        SELECT version.id
                        FROM story_versions version
                        JOIN stories story ON story.id = version.story_id
                        WHERE story.slug = ? AND version.version_number = ?
                    ) AND relationship.knower_character_id = relationship.known_character_id
                    """, Integer.class, slug, latestVersion)).isZero();

            Integer sourceEvidence = evidenceCount(slug, 1);
            Integer upgradedEvidence = evidenceCount(slug, latestVersion);
            assertThat(upgradedEvidence).isEqualTo(sourceEvidence).isPositive();
        }
    }

    private Integer evidenceCount(String slug, int versionNumber) {
        return jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM evidence item
                JOIN story_versions version ON version.id = item.story_version_id
                JOIN stories story ON story.id = version.story_id
                WHERE story.slug = ? AND version.version_number = ?
                """, Integer.class, slug, versionNumber);
    }
}
