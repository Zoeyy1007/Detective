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

    @Test
    void persistsPromptCacheUsageForCompletedTurnReplay() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V17__add_message_cache_usage.sql"
        ));

        assertThat(migration)
                .contains("cached_input_tokens")
                .contains("cache_write_tokens")
                .contains("NOT NULL DEFAULT 0");
    }

    @Test
    void restoresMappedSchemaAndAddsIdempotencyAndCorrelationConstraints() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V18__harden_dialogue_failures_and_ids.sql"
        ));

        assertThat(migration)
                .contains("game_instructions_markdown")
                .contains("failure_error_id")
                .contains("dialogue_turn_attempts")
                .contains("attempt_id UUID NOT NULL UNIQUE")
                .contains("dialogue_turns_player_message_uk")
                .contains("dialogue_turns_character_message_uk")
                .contains("client_request_id")
                .contains("processed_game_commands")
                .contains("UNIQUE (game_session_id, command_id)");
    }

    @Test
    void restoresTheDeletedPackagedInstructionContent() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/java/db/migration/V19__restore_packaged_game_instructions.java"
        ));

        assertThat(migration)
                .contains("GAME_INSTRUCTIONS.md")
                .contains("UPDATE story_versions")
                .contains("game_instructions_markdown = COALESCE")
                .contains("solution_json = ?::jsonb");
    }
}
