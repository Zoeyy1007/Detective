package com.example.detective;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class GuestAccountMigrationContractTest {
    @Test
    void supportsGuestsAndOneTimePasswordResetTokens() throws IOException {
        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V27__add_guest_accounts_and_password_resets.sql"
        ));

        assertThat(migration)
                .contains("ALTER COLUMN email DROP NOT NULL")
                .contains("account_type")
                .contains("password_reset_tokens")
                .contains("token_hash VARCHAR(64) NOT NULL UNIQUE")
                .contains("used_at TIMESTAMPTZ");
    }
}
