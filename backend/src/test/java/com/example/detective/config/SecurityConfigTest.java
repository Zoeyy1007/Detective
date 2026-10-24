package com.example.detective.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class SecurityConfigTest {
    private final PasswordEncoder passwordEncoder = new SecurityConfig().passwordEncoder();

    @Test
    void newPasswordsUseArgon2id() {
        String encoded = passwordEncoder.encode("a long and unique detective passphrase");

        assertThat(encoded).startsWith("{argon2}");
        assertThat(passwordEncoder.matches("a long and unique detective passphrase", encoded)).isTrue();
    }

    @Test
    void existingUnprefixedBcryptPasswordsStillWork() {
        String legacyHash = new BCryptPasswordEncoder(10).encode("old password");

        assertThat(passwordEncoder.matches("old password", legacyHash)).isTrue();
    }
}
