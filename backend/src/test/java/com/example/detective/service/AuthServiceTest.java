package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.dto.RegisterRequest;
import com.example.detective.model.AuthSession;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.AuthSessionRepository;
import com.example.detective.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final AuthService service = new AuthService(users, sessions, passwords, 30);

    @Test
    void registersAnEnabledPlayerWithAHashedPasswordAndSession() {
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.empty());
        when(passwords.encode("strong-password")).thenReturn("bcrypt-hash");
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.register(new RegisterRequest(
                " Player@Example.com ", "  New Player  ", "strong-password"
        ));

        ArgumentCaptor<UserAccount> user = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getEmail()).isEqualTo("player@example.com");
        assertThat(user.getValue().getDisplayName()).isEqualTo("New Player");
        assertThat(user.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(user.getValue().isAccountEnabled()).isTrue();
        assertThat(user.getValue().isCreatorActivated()).isFalse();
        assertThat(response.token()).isNotBlank();
        assertThat(response.creatorActivated()).isFalse();
        verify(sessions).save(any(AuthSession.class));
    }

    @Test
    void rejectsAnExistingEmailWithoutCreatingAnotherAccount() {
        when(users.findByEmailIgnoreCase("player@example.com"))
                .thenReturn(Optional.of(mock(UserAccount.class)));

        assertThatThrownBy(() -> service.register(new RegisterRequest(
                "PLAYER@example.com", "Player", "strong-password"
        ))).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("already exists");

        verify(users, never()).save(any());
        verify(sessions, never()).save(any());
    }

    @Test
    void rejectsPasswordsThatExceedBcryptsByteLimit() {
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(new RegisterRequest(
                "player@example.com", "Player", "🕵️".repeat(19)
        ))).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("72 UTF-8 bytes");

        verify(passwords, never()).encode(any());
        verify(users, never()).save(any());
    }
}
