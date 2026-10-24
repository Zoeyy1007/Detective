package com.example.detective.service;

import com.example.detective.dto.AuthResponse;
import com.example.detective.dto.LoginRequest;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.model.AuthSession;
import com.example.detective.model.PasswordResetToken;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.AuthSessionRepository;
import com.example.detective.repository.PasswordResetTokenRepository;
import com.example.detective.repository.UserRepository;
import com.example.detective.security.AuthenticatedUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> BLOCKED_PASSWORDS = Set.of(
            "passwordpassword", "password123456", "123456789012345", "qwertyuiop12345",
            "letmeinletmein", "detectivedetective", "correcthorsebatterystaple"
    );

    private final UserRepository userRepository;
    private final AuthSessionRepository sessionRepository;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailer resetMailer;
    private final Duration sessionLifetime;
    private final Duration guestSessionLifetime;
    private final Duration resetLifetime;

    public AuthService(
            UserRepository userRepository,
            AuthSessionRepository sessionRepository,
            PasswordResetTokenRepository resetTokens,
            PasswordEncoder passwordEncoder,
            PasswordResetMailer resetMailer,
            @Value("${app.auth.session-days:30}") long sessionDays,
            @Value("${app.auth.guest-session-days:180}") long guestSessionDays,
            @Value("${app.auth.reset-minutes:20}") long resetMinutes
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.resetMailer = resetMailer;
        this.sessionLifetime = Duration.ofDays(sessionDays);
        this.guestSessionLifetime = Duration.ofDays(guestSessionDays);
        this.resetLifetime = Duration.ofMinutes(resetMinutes);
    }

    @Transactional
    public IssuedSession createVisitor() {
        UserAccount guest = userRepository.save(UserAccount.guest());
        return createSession(guest, guestSessionLifetime);
    }

    @Transactional
    public IssuedSession login(LoginRequest request) {
        UserAccount user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(this::invalidCredentials);
        String passwordHash = user.getPasswordHash();
        if (!user.isAccountEnabled() || user.isGuest() || passwordHash == null
                || !passwordEncoder.matches(request.password(), passwordHash)) {
            throw invalidCredentials();
        }
        String portal = request.portal().trim().toUpperCase(Locale.ROOT);
        if (!"PLAYER".equals(portal) && !"CREATOR".equals(portal)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Portal must be PLAYER or CREATOR.");
        }
        if ("CREATOR".equals(portal) && !user.isCreatorActivated()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Creator access is not activated for this account.");
        }
        if (!passwordHash.startsWith("{argon2}")) {
            user.resetPassword(passwordEncoder.encode(request.password()));
        }
        return createSession(user, sessionLifetime);
    }

    @Transactional
    public IssuedSession register(RegisterRequest request, UUID currentUserId, String currentToken) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        validatePassword(request.password());

        UserAccount user;
        if (currentUserId == null) {
            user = userRepository.save(UserAccount.registerPlayer(
                    email, request.displayName().trim(), passwordEncoder.encode(request.password())
            ));
        } else {
            user = userRepository.findByIdForUpdate(currentUserId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session is invalid."));
            if (!user.isGuest()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This session already belongs to an account.");
            }
            user.register(email, request.displayName().trim(), passwordEncoder.encode(request.password()));
            logout(currentToken);
        }
        return createSession(user, sessionLifetime);
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return null;
        return sessionRepository.findByTokenHash(hash(rawToken))
                .filter(session -> session.isActive(Instant.now()))
                .map(AuthSession::getUser)
                .map(this::principal)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public AuthResponse current(UUID userId) {
        return userRepository.findById(userId)
                .map(user -> response(null, user))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session is invalid."));
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        sessionRepository.findByTokenHash(hash(rawToken)).ifPresent(session -> session.revoke(Instant.now()));
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmailIgnoreCase(email)
                .filter(user -> !user.isGuest() && user.isAccountEnabled())
                .ifPresent(user -> {
                    resetTokens.invalidateAllForUser(user.getId());
                    String rawToken = newToken();
                    resetTokens.save(new PasswordResetToken(
                            user, hash(rawToken), Instant.now().plus(resetLifetime)
                    ));
                    resetMailer.send(user.getEmail(), rawToken);
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String password) {
        validatePassword(password);
        Instant now = Instant.now();
        PasswordResetToken token = resetTokens.findByTokenHash(hash(rawToken))
                .filter(candidate -> candidate.isActive(now))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Password reset link is invalid or expired."
                ));
        UserAccount user = token.getUser();
        user.resetPassword(passwordEncoder.encode(password));
        resetTokens.invalidateAllForUser(user.getId());
        token.use(now);
        sessionRepository.revokeAllForUser(user.getId());
    }

    private void validatePassword(String password) {
        if (BLOCKED_PASSWORDS.contains(password.toLowerCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a less common password.");
        }
    }

    private IssuedSession createSession(UserAccount user, Duration lifetime) {
        String rawToken = newToken();
        Instant expiresAt = Instant.now().plus(lifetime);
        sessionRepository.save(new AuthSession(user, hash(rawToken), expiresAt));
        return new IssuedSession(rawToken, lifetime, response(expiresAt, user));
    }

    private AuthResponse response(Instant expiresAt, UserAccount user) {
        return new AuthResponse(
                expiresAt, user.getId(), user.getEmail(), user.getDisplayName(), user.isGuest(),
                user.isCreatorActivated(), user.isBackstageAdmin()
        );
    }

    private AuthenticatedUser principal(UserAccount user) {
        return new AuthenticatedUser(
                user.getId(), user.getEmail(), user.getDisplayName(), user.isGuest(),
                user.isCreatorActivated(), user.isBackstageAdmin()
        );
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
    }

    public record IssuedSession(String token, Duration lifetime, AuthResponse response) {
    }
}
