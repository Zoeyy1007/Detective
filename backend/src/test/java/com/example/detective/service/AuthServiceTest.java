package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.dto.LoginRequest;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.model.AuthSession;
import com.example.detective.model.PasswordResetToken;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.AuthSessionRepository;
import com.example.detective.repository.PasswordResetTokenRepository;
import com.example.detective.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final AuthSessionRepository sessions = mock(AuthSessionRepository.class);
    private final PasswordResetTokenRepository resetTokens = mock(PasswordResetTokenRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final PasswordResetMailer mailer = mock(PasswordResetMailer.class);
    private final AuthService service = new AuthService(
            users, sessions, resetTokens, passwords, mailer, 30, 180, 20
    );

    @Test
    void registersAnEnabledPlayerWithAHashedPasswordAndSession() {
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.empty());
        when(passwords.encode("a-strong-password")).thenReturn("argon2-hash");
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var issued = service.register(new RegisterRequest(
                " Player@Example.com ", "  New Player  ", "a-strong-password"
        ), null, null);

        ArgumentCaptor<UserAccount> user = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getEmail()).isEqualTo("player@example.com");
        assertThat(user.getValue().getDisplayName()).isEqualTo("New Player");
        assertThat(user.getValue().getPasswordHash()).isEqualTo("argon2-hash");
        assertThat(user.getValue().isGuest()).isFalse();
        assertThat(issued.token()).isNotBlank();
        assertThat(issued.response().guest()).isFalse();
        verify(sessions).save(any(AuthSession.class));
    }

    @Test
    void upgradesAGuestWithoutChangingItsIdentity() {
        UUID guestId = UUID.randomUUID();
        UserAccount guest = UserAccount.guest();
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.empty());
        when(users.findByIdForUpdate(guestId)).thenReturn(Optional.of(guest));
        when(passwords.encode("a-strong-password")).thenReturn("argon2-hash");

        service.register(new RegisterRequest(
                "player@example.com", "Player", "a-strong-password"
        ), guestId, "old-guest-token");

        assertThat(guest.isGuest()).isFalse();
        assertThat(guest.getEmail()).isEqualTo("player@example.com");
        verify(users, never()).save(any(UserAccount.class));
        verify(sessions).save(any(AuthSession.class));
    }

    @Test
    void upgradesALegacyBcryptHashAfterSuccessfulLogin() {
        UserAccount user = UserAccount.registerPlayer(
                "player@example.com", "Player", "$2a$10$legacy"
        );
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.of(user));
        when(passwords.matches("old-password", "$2a$10$legacy")).thenReturn(true);
        when(passwords.encode("old-password")).thenReturn("{argon2}new-hash");

        service.login(new LoginRequest("player@example.com", "old-password", "PLAYER"));

        assertThat(user.getPasswordHash()).isEqualTo("{argon2}new-hash");
        verify(sessions).save(any(AuthSession.class));
    }

    @Test
    void rejectsAnExistingEmailWithoutCreatingAnotherAccount() {
        when(users.findByEmailIgnoreCase("player@example.com"))
                .thenReturn(Optional.of(mock(UserAccount.class)));

        assertThatThrownBy(() -> service.register(new RegisterRequest(
                "PLAYER@example.com", "Player", "a-strong-password"
        ), null, null)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("already exists");

        verify(users, never()).save(any());
        verify(sessions, never()).save(any());
    }

    @Test
    void rejectsACommonPassword() {
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(new RegisterRequest(
                "player@example.com", "Player", "passwordpassword"
        ), null, null)).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("less common");

        verify(passwords, never()).encode(any());
    }

    @Test
    void issuesAOneTimeResetTokenForARegisteredAccount() {
        UserAccount user = mock(UserAccount.class);
        UUID userId = UUID.randomUUID();
        when(user.getId()).thenReturn(userId);
        when(user.getEmail()).thenReturn("player@example.com");
        when(user.isAccountEnabled()).thenReturn(true);
        when(users.findByEmailIgnoreCase("player@example.com")).thenReturn(Optional.of(user));

        service.requestPasswordReset(" Player@Example.com ");

        verify(resetTokens).invalidateAllForUser(userId);
        verify(resetTokens).save(any(PasswordResetToken.class));
        verify(mailer).send(eq("player@example.com"), anyString());
    }

    @Test
    void resetChangesTheHashAndRevokesExistingSessions() {
        UserAccount user = mock(UserAccount.class);
        PasswordResetToken token = mock(PasswordResetToken.class);
        UUID userId = UUID.randomUUID();
        when(token.isActive(any(Instant.class))).thenReturn(true);
        when(token.getUser()).thenReturn(user);
        when(user.getId()).thenReturn(userId);
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        when(passwords.encode("another-strong-password")).thenReturn("new-argon2-hash");

        service.resetPassword("one-time-token", "another-strong-password");

        verify(user).resetPassword("new-argon2-hash");
        verify(resetTokens).invalidateAllForUser(userId);
        verify(token).use(any(Instant.class));
        verify(sessions).revokeAllForUser(userId);
    }
}
