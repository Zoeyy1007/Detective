package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class DialogueTurnMigrationContractTest {
    @Test
    void enforcesOneRecoverablePendingTurnPerGame() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V16__harden_dialogue_turn_lifecycle.sql"
        ));

        assertThat(migration)
                .contains("ON dialogue_turns (game_session_id)")
                .contains("WHERE status = 'PENDING'")
                .contains("processing_started_at")
                .contains("attempt_count")
                .contains("current_attempt_id")
                .contains("provider_response_id")
                .contains("session_version")
                .doesNotContain("ON dialogue_turns (conversation_id)");
    }
}
