package com.example.detective.controller;

import com.example.detective.dto.AuthResponse;
import com.example.detective.dto.ForgotPasswordRequest;
import com.example.detective.dto.LoginRequest;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.dto.ResetPasswordRequest;
import com.example.detective.security.AuthenticatedUser;
import com.example.detective.security.SessionCookieService;
import com.example.detective.service.AuthAttemptLimiter;
import com.example.detective.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final SessionCookieService cookies;
    private final AuthAttemptLimiter attempts;

    public AuthController(
            AuthService authService, SessionCookieService cookies, AuthAttemptLimiter attempts
    ) {
        this.authService = authService;
        this.cookies = cookies;
        this.attempts = attempts;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/visitor")
    public ResponseEntity<AuthResponse> visitor(
            @AuthenticationPrincipal AuthenticatedUser user, HttpServletRequest request
    ) {
        if (user != null) return ResponseEntity.ok(authService.current(user.id()));
        attempts.check("visitor:" + clientKey(request), 30, Duration.ofHours(1));
        return issued(authService.createVisitor(), HttpStatus.CREATED);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest
    ) {
        String key = "login:" + clientKey(servletRequest) + ":"
                + request.email().trim().toLowerCase(Locale.ROOT);
        attempts.check(key, 10, Duration.ofMinutes(15));
        AuthService.IssuedSession result = authService.login(request);
        authService.logout(cookies.read(servletRequest));
        attempts.clear(key);
        return issued(result, HttpStatus.OK);
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest servletRequest
    ) {
        attempts.check("register:" + clientKey(servletRequest), 10, Duration.ofHours(1));
        UUID currentUserId = user == null ? null : user.id();
        AuthService.IssuedSession result = authService.register(
                request, currentUserId, cookies.read(servletRequest)
        );
        return issued(result, HttpStatus.CREATED);
    }

    @GetMapping("/me")
    public AuthResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return authService.current(user.id());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        authService.logout(cookies.read(request));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clearHeader())
                .build();
    }

    @PostMapping("/password/forgot")
    public ResponseEntity<Void> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest servletRequest
    ) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        attempts.check("forgot-ip:" + clientKey(servletRequest), 10, Duration.ofHours(1));
        attempts.check("forgot-email:" + email, 3, Duration.ofHours(1));
        authService.requestPasswordReset(email);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request, HttpServletRequest servletRequest
    ) {
        attempts.check("reset:" + clientKey(servletRequest), 10, Duration.ofMinutes(15));
        authService.resetPassword(request.token(), request.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookies.clearHeader())
                .build();
    }

    private ResponseEntity<AuthResponse> issued(AuthService.IssuedSession session, HttpStatus status) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookies.header(session.token(), session.lifetime()))
                .body(session.response());
    }

    private String clientKey(HttpServletRequest request) {
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
