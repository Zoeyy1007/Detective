package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class StoryWorldContextMigrationContractTest {
    @Test
    void preservesExistingPublicFactsAndAddsSeparateWorldContextFields() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V21__split_story_world_context.sql"
        ));

        assertThat(migration)
                .contains("RENAME COLUMN public_facts_markdown TO initial_public_facts_markdown")
                .contains("setting_markdown TEXT")
                .contains("social_norms_markdown TEXT")
                .contains("world_rules_markdown TEXT");
    }
}
