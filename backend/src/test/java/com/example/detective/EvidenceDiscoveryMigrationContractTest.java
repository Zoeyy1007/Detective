package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class EvidenceDiscoveryMigrationContractTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void upgradesVersion28AndPreservesExistingDiscoveriesAndInitialEvidence() {
        migrate("evidence_upgrade", "28");
        var jdbc = jdbc("evidence_upgrade");
        UUID version = jdbc.queryForObject("SELECT id FROM story_versions LIMIT 1", UUID.class);
        UUID evidence = jdbc.queryForObject("SELECT id FROM evidence WHERE story_version_id = ? AND initial_visible LIMIT 1",
                UUID.class, version);
        UUID session = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO game_sessions (id, story_version_id, player_user_id, status)
                VALUES (?, ?, '00000000-0000-0000-0000-000000000001', 'ACTIVE')
                """, session, version);
        jdbc.update("""
                INSERT INTO session_evidence (id, game_session_id, evidence_id, source_type, source_key, discovered_at)
                VALUES (?, ?, ?, 'INITIAL', 'story-start', TIMESTAMPTZ '2026-09-15 12:00:00+00')
                """, UUID.randomUUID(), session, evidence);
        UUID unowned = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO evidence (id, story_version_id, evidence_key, title, evidence_type, initial_visible)
                VALUES (?, ?, 'unowned-statement', 'Statement without a mapped speaker', 'Statements', FALSE)
                """, unowned, version);
        var discoveries = jdbc.queryForList("SELECT to_jsonb(row)::text FROM session_evidence row ORDER BY id", String.class);
        var initial = jdbc.queryForList("SELECT id FROM evidence WHERE initial_visible ORDER BY id", UUID.class);
        var originalContent = jdbc.queryForList("SELECT content_markdown FROM evidence ORDER BY id", String.class);

        assertThat(migrate("evidence_upgrade", "29")).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT to_jsonb(row)::text FROM session_evidence row ORDER BY id", String.class)).isEqualTo(discoveries);
        assertThat(jdbc.queryForList("SELECT id FROM evidence WHERE initial_visible ORDER BY id", UUID.class)).isEqualTo(initial);
        assertThat(jdbc.queryForList("SELECT content_markdown FROM evidence ORDER BY id", String.class)).isEqualTo(originalContent);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM evidence WHERE initial_visible AND discovery_configuration_json IS NOT NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT category FROM evidence WHERE id = ?", String.class, unowned)).isEqualTo("TESTIMONY");
        assertThat(jdbc.queryForObject("SELECT testimony_character_id FROM evidence WHERE id = ?", UUID.class, unowned)).isNull();
        assertThat(jdbc.queryForObject("SELECT discovery_configuration_json::text FROM evidence WHERE id = ?", String.class, unowned)).isNull();
        assertMigratedMetadata(jdbc);
        assertThat(migrate("evidence_upgrade", "29")).isZero();
    }

    @Test
    void migratesCleanDatabaseAndEnforcesCategoryAndOwnerConstraints() {
        migrate("evidence_clean", "latest");
        var jdbc = jdbc("evidence_clean");
        assertMigratedMetadata(jdbc);
        UUID initial = jdbc.queryForObject("SELECT id FROM evidence WHERE initial_visible LIMIT 1", UUID.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE evidence SET category = 'UNKNOWN' WHERE id = ?", initial))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE evidence SET discovery_configuration_json = '{}'::jsonb WHERE id = ?", initial))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        UUID record = jdbc.queryForObject("SELECT id FROM evidence WHERE category = 'RECORD' AND NOT initial_visible LIMIT 1", UUID.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE evidence SET discovery_configuration_json = '{}'::jsonb WHERE id = ?", record))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        UUID testimony = jdbc.queryForObject("SELECT id FROM evidence WHERE testimony_character_id IS NOT NULL LIMIT 1", UUID.class);
        UUID foreignCharacter = jdbc.queryForObject("""
                SELECT id FROM characters WHERE story_version_id <> (SELECT story_version_id FROM evidence WHERE id = ?) LIMIT 1
                """, UUID.class, testimony);
        assertThatThrownBy(() -> jdbc.update("UPDATE evidence SET testimony_character_id = ? WHERE id = ?", foreignCharacter, testimony))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private void assertMigratedMetadata(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM evidence WHERE category = 'RECORD'", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM evidence WHERE category = 'TESTIMONY' AND testimony_character_id IS NOT NULL", Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM evidence WHERE testimony_character_id IS NOT NULL
                    AND discovery_configuration_json #>> '{testimony,unlockMode}' = 'FIRST_SUBSTANTIVE_REPLY'
                """, Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM evidence WHERE category = 'RECORD'
                    AND jsonb_array_length(discovery_configuration_json #> '{recordSearch,aliases}') > 0
                """, Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM rule_actions WHERE action_type = 'UNLOCK_EVIDENCE'", Integer.class)).isPositive();
    }

    private int migrate(String schema, String target) {
        return Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema).target(target).load().migrate().migrationsExecuted;
    }

    private JdbcTemplate jdbc(String schema) {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        dataSource.setSchema(schema);
        return new JdbcTemplate(dataSource);
    }
}
