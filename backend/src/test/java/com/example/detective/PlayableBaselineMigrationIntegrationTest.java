package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class PlayableBaselineMigrationIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void upgradesTheInspectedEvidenceHistoryWithoutChangingAccountsGamesOrDiscoveries() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .target("29").load().migrate();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        UUID version = jdbc.queryForObject("SELECT id FROM story_versions WHERE status = 'PUBLISHED' LIMIT 1", UUID.class);
        UUID game = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO game_sessions (id, story_version_id, player_user_id, status)
                VALUES (?, ?, '00000000-0000-0000-0000-000000000001', 'ACTIVE')
                """, game, version);
        jdbc.update("""
                INSERT INTO session_evidence (id, game_session_id, evidence_id, source_type, source_key)
                SELECT ?, ?, id, 'INITIAL', 'story-start' FROM evidence
                WHERE story_version_id = ? AND initial_visible LIMIT 1
                """, UUID.randomUUID(), game, version);
        var accounts = jdbc.queryForList("SELECT id, email, password_hash FROM users ORDER BY id");
        var games = jdbc.queryForList("SELECT to_jsonb(row)::text FROM game_sessions row ORDER BY id", String.class);
        var discoveries = jdbc.queryForList("SELECT to_jsonb(row)::text FROM session_evidence row ORDER BY id", String.class);
        var flyway = Flyway.configure().dataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()).load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(2);
        assertThat(jdbc.queryForList("SELECT id, email, password_hash FROM users ORDER BY id")).isEqualTo(accounts);
        assertThat(jdbc.queryForList("SELECT to_jsonb(row)::text FROM game_sessions row ORDER BY id", String.class)).isEqualTo(games);
        assertThat(jdbc.queryForList("SELECT to_jsonb(row)::text FROM session_evidence row ORDER BY id", String.class)).isEqualTo(discoveries);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE account_type <> 'REGISTERED'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM story_versions WHERE status = 'PUBLISHED' AND published_title IS NULL", Integer.class)).isZero();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
