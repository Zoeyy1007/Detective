package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.support.PostgresIntegrationTest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class DialogueTurnConcurrencyTest extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    private UUID gameId;
    private UUID conversationId;
    private UUID characterId;
    private UUID playerMessageId;

    @BeforeEach
    void seedMinimumDialogueGraph() {
        String suffix = UUID.randomUUID().toString();
        UUID userId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        UUID storyVersionId = UUID.randomUUID();
        gameId = UUID.randomUUID();
        characterId = UUID.randomUUID();
        conversationId = UUID.randomUUID();
        playerMessageId = UUID.randomUUID();

        jdbc.update("insert into users (id,email,display_name) values (?,?,?)",
                userId, suffix + "@example.test", "Phase 7 Player");
        jdbc.update("insert into stories (id,slug,case_number,code,title,created_by_user_id) values (?,?,?,?,?,?)",
                storyId, "phase7-" + suffix, Math.abs(suffix.hashCode()), "P7-" + suffix, "Phase 7", userId);
        jdbc.update("insert into story_versions (id,story_id,version_number,status) values (?,?,?,?)",
                storyVersionId, storyId, 1, "PUBLISHED");
        jdbc.update("insert into characters (id,story_version_id,character_key,name,character_type) values (?,?,?,?,?)",
                characterId, storyVersionId, "witness", "Witness", "WITNESS");
        jdbc.update("insert into game_sessions (id,story_version_id,player_user_id,status) values (?,?,?,?)",
                gameId, storyVersionId, userId, "ACTIVE");
        jdbc.update("insert into conversations (id,game_session_id,character_id) values (?,?,?)",
                conversationId, gameId, characterId);
        jdbc.update("insert into messages (id,conversation_id,message_role,content) values (?,?,?,?)",
                playerMessageId, conversationId, "PLAYER", "Question");
    }

    @Test
    void enforcesOnePendingTurnPerGameAcrossDifferentClientIds() {
        insertPending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        assertThatThrownBy(() -> insertPending(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(pendingTurnCount()).isEqualTo(1);
    }

    @Test
    void enforcesOneTurnPerClientIdEvenAfterTheFirstTurnCompletes() {
        UUID clientTurnId = UUID.randomUUID();
        UUID firstTurnId = UUID.randomUUID();
        insertPending(firstTurnId, clientTurnId, UUID.randomUUID());
        jdbc.update("update dialogue_turns set status='COMPLETED', completed_at=? where id=?",
                Timestamp.from(Instant.now()), firstTurnId);

        assertThatThrownBy(() -> insertPending(UUID.randomUUID(), clientTurnId, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);

        Integer count = jdbc.queryForObject(
                "select count(*) from dialogue_turns where game_session_id=? and client_turn_id=?",
                Integer.class, gameId, clientTurnId);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void concurrentTransactionsCannotBothCreatePendingTurnsForOneGame() throws Exception {
        try (Connection first = dataSource.getConnection();
             var executor = Executors.newSingleThreadExecutor()) {
            first.setAutoCommit(false);
            insertPending(first, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            var secondAttempt = executor.submit(() -> {
                try (Connection second = dataSource.getConnection()) {
                    second.setAutoCommit(false);
                    try {
                        insertPending(second, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
                        second.commit();
                        return null;
                    } catch (SQLException failure) {
                        second.rollback();
                        return failure.getSQLState();
                    }
                }
            });

            first.commit();

            assertThat(secondAttempt.get(5, TimeUnit.SECONDS)).isEqualTo("23505");
            assertThat(pendingTurnCount()).isEqualTo(1);
        }
    }

    private void insertPending(UUID turnId, UUID clientTurnId, UUID attemptId) {
        jdbc.update("""
                insert into dialogue_turns (
                    id, game_session_id, conversation_id, character_id, player_message_id,
                    client_turn_id, status, expected_context_revision, processing_started_at,
                    current_attempt_id
                ) values (?,?,?,?,?,?,?,?,?,?)
                """,
                turnId, gameId, conversationId, characterId, playerMessageId,
                clientTurnId, "PENDING", 0L, Timestamp.from(Instant.now()), attemptId);
    }

    private void insertPending(
            Connection connection, UUID turnId, UUID clientTurnId, UUID attemptId
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                insert into dialogue_turns (
                    id, game_session_id, conversation_id, character_id, player_message_id,
                    client_turn_id, status, expected_context_revision, processing_started_at,
                    current_attempt_id
                ) values (?,?,?,?,?,?,?,?,?,?)
                """)) {
            statement.setObject(1, turnId);
            statement.setObject(2, gameId);
            statement.setObject(3, conversationId);
            statement.setObject(4, characterId);
            statement.setObject(5, playerMessageId);
            statement.setObject(6, clientTurnId);
            statement.setString(7, "PENDING");
            statement.setLong(8, 0L);
            statement.setTimestamp(9, Timestamp.from(Instant.now()));
            statement.setObject(10, attemptId);
            statement.executeUpdate();
        }
    }

    private int pendingTurnCount() {
        return jdbc.queryForObject(
                "select count(*) from dialogue_turns where game_session_id=? and status='PENDING'",
                Integer.class, gameId);
    }
}
