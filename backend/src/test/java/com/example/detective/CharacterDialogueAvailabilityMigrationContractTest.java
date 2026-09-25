package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CharacterDialogueAvailabilityMigrationContractTest {
    @Test
    void keepsExistingCharactersAvailableWhenAddingTheRequiredFlag() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V23__add_character_dialogue_availability.sql"
        ));

        assertThat(migration)
                .contains("dialogue_available BOOLEAN NOT NULL DEFAULT TRUE");
    }
}
