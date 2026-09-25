package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class BackstageMigrationContractTest {
    @Test
    void bootstrapsAdminAuditsCreatorAccessAndStoresServerTimings() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V22__add_backstage_administration.sql"
        ));

        assertThat(migration)
                .contains("backstage_admin")
                .contains("system.testing@detective.local")
                .contains("creator_access_audit")
                .contains("provider_ms")
                .contains("retrieval_ms");
    }
}
