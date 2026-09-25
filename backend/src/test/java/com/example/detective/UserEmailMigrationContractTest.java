package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class UserEmailMigrationContractTest {
    @Test
    void enforcesCaseInsensitiveEmailUniqueness() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V20__enforce_case_insensitive_user_emails.sql"
        ));

        assertThat(migration)
                .contains("lower(email)")
                .contains("UNIQUE INDEX");
    }
}
