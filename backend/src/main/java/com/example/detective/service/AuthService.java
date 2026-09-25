package com.example.detective.service;

import com.example.detective.dto.AuthResponse;
import com.example.detective.dto.LoginRequest;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.model.AuthSession;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.AuthSessionRepository;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final AuthSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final Duration sessionLifetime;

    public AuthService(
            UserRepository userRepository,
            AuthSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.auth.session-days:30}") long sessionDays
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionLifetime = Duration.ofDays(sessionDays);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        UserAccount user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(this::invalidCredentials);
        if (!user.isAccountEnabled() || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        String portal = request.portal().trim().toUpperCase(Locale.ROOT);
        if (!"PLAYER".equals(portal) && !"CREATOR".equals(portal)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Portal must be PLAYER or CREATOR.");
        }
        if ("CREATOR".equals(portal) && !user.isCreatorActivated()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Creator access is not activated for this account.");
        }
        return createSession(user);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "An account with this email already exists."
            );
        }
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Password must be at most 72 UTF-8 bytes."
            );
        }
        UserAccount user = userRepository.save(UserAccount.registerPlayer(
                email, request.displayName().trim(), passwordEncoder.encode(request.password())
        ));
        return createSession(user);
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

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        sessionRepository.findByTokenHash(hash(rawToken)).ifPresent(session -> session.revoke(Instant.now()));
    }

    private AuthResponse response(String token, Instant expiresAt, UserAccount user) {
        return new AuthResponse(
                token, expiresAt, user.getId(), user.getEmail(), user.getDisplayName(),
                user.isCreatorActivated(), user.isBackstageAdmin()
        );
    }

    private AuthResponse createSession(UserAccount user) {
        String rawToken = newToken();
        Instant expiresAt = Instant.now().plus(sessionLifetime);
        sessionRepository.save(new AuthSession(user, hash(rawToken), expiresAt));
        return response(rawToken, expiresAt, user);
    }

    private AuthenticatedUser principal(UserAccount user) {
        return new AuthenticatedUser(
                user.getId(), user.getEmail(), user.getDisplayName(),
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
}
