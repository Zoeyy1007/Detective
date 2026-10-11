package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class GameStateTreeRemovalMigrationIntegrationTest {
    private static final List<String> TREE_TABLES = List.of(
            "game_state_evidence_unlocks", "game_state_transitions", "game_states"
    );

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void upgradesPopulatedVersion27WithoutChangingRetainedData() {
        var flyway = migration("tree_upgrade", "27");
        flyway.migrate();
        var jdbc = jdbc("tree_upgrade");
        UUID version = jdbc.queryForObject("SELECT id FROM story_versions LIMIT 1", UUID.class);
        UUID character = jdbc.queryForObject(
                "SELECT id FROM characters WHERE story_version_id = ? LIMIT 1", UUID.class, version);
        UUID evidence = jdbc.queryForObject(
                "SELECT id FROM evidence WHERE story_version_id = ? LIMIT 1", UUID.class, version);
        UUID fact = UUID.randomUUID();
        UUID event = UUID.randomUUID();
        UUID root = UUID.randomUUID();
        UUID child = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();

        jdbc.update("INSERT INTO facts (id, story_version_id, fact_key, title) VALUES (?, ?, ?, ?)",
                fact, version, "migration-fact", "Retained fact");
        jdbc.update("""
                INSERT INTO events (id, story_version_id, event_key, title, event_kind, event_date)
                VALUES (?, ?, ?, ?, 'HISTORICAL', DATE '2026-09-15')
                """, event, version, "migration-event", "Retained event");
        jdbc.update("INSERT INTO game_states (id, story_version_id, state_key, state_number) VALUES (?, ?, ?, ?)",
                root, version, "migration-root", 100);
        jdbc.update("INSERT INTO game_states (id, story_version_id, state_key, state_number) VALUES (?, ?, ?, ?)",
                child, version, "migration-child", 101);
        jdbc.update("""
                INSERT INTO game_state_transitions (
                    id, story_version_id, source_state_id, target_state_id, event_id,
                    asked_character_id, asked_about_keyword
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), version, root, child, event, character, "meeting");
        jdbc.update("INSERT INTO game_state_evidence_unlocks (state_id, evidence_id) VALUES (?, ?)",
                child, evidence);
        jdbc.update("""
                INSERT INTO game_sessions (id, story_version_id, player_user_id, status, state_json)
                VALUES (?, ?, '00000000-0000-0000-0000-000000000001', 'ACTIVE',
                        '{"authorization": true, "archiveUnlocked": false}'::jsonb)
                """, session, version);
        jdbc.update("""
                INSERT INTO session_evidence (id, game_session_id, evidence_id, source_type, source_key)
                VALUES (?, ?, ?, 'INITIAL', 'story-start')
                """, UUID.randomUUID(), session, evidence);
        jdbc.update("INSERT INTO session_facts (id, game_session_id, fact_id) VALUES (?, ?, ?)",
                UUID.randomUUID(), session, fact);
        jdbc.update("INSERT INTO session_events (id, game_session_id, event_key, event_type) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), session, "migration-event", "EVENT_DISCOVERED");
        jdbc.update("INSERT INTO conversations (id, game_session_id, character_id) VALUES (?, ?, ?)",
                conversation, session, character);
        jdbc.update("INSERT INTO messages (id, conversation_id, message_role, content) VALUES (?, ?, 'PLAYER', ?)",
                UUID.randomUUID(), conversation, "Retained interview");
        Map<String, List<String>> before = retainedData(jdbc);

        assertThat(migration("tree_upgrade", "latest").migrate().migrationsExecuted).isEqualTo(1);

        assertTreeAbsent(jdbc);
        assertThat(retainedData(jdbc)).isEqualTo(before);
        assertThat(migration("tree_upgrade", "latest").migrate().migrationsExecuted).isZero();
    }

    @Test
    void migratesAnEmptyDatabaseThroughHistoricalMigrationsAndRemovesTheTree() {
        migration("tree_clean", "latest").migrate();
        var jdbc = jdbc("tree_clean");

        assertTreeAbsent(jdbc);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM evidence", Long.class)).isPositive();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM story_versions", Long.class)).isPositive();
    }

    @Test
    void rejectsAnUnexpectedDependencyWithoutPartiallyDroppingTheTree() {
        migration("tree_dependency", "27").migrate();
        var jdbc = jdbc("tree_dependency");
        jdbc.execute("CREATE TABLE unexpected_dependency (state_id UUID REFERENCES game_states(id))");
        var before = retainedData(jdbc);

        assertThatThrownBy(() -> migration("tree_dependency", "latest").migrate())
                .isInstanceOf(FlywayException.class);

        assertThat(jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema()",
                String.class)).containsAll(TREE_TABLES);
        assertThat(retainedData(jdbc)).isEqualTo(before);
    }

    private Flyway migration(String schema, String target) {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema)
                .defaultSchema(schema)
                .target(target)
                .load();
    }

    private JdbcTemplate jdbc(String schema) {
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(), POSTGRES.getPassword()
        );
        dataSource.setSchema(schema);
        return new JdbcTemplate(dataSource);
    }

    private void assertTreeAbsent(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema()",
                String.class)).doesNotContainAnyElementsOf(TREE_TABLES);
    }

    private Map<String, List<String>> retainedData(JdbcTemplate jdbc) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY tablename",
                String.class).stream()
                .filter(table -> !TREE_TABLES.contains(table) && !"flyway_schema_history".equals(table))
                .forEach(table -> result.put(table, jdbc.queryForList(
                        "SELECT to_jsonb(row)::text FROM \"" + table + "\" row ORDER BY 1", String.class)));
        return result;
    }
}
