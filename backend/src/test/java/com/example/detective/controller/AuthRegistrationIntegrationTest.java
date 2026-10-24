package com.example.detective.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.detective.dto.AuthResponse;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.exception.ApiExceptionHandler;
import com.example.detective.security.SessionCookieService;
import com.example.detective.service.AuthAttemptLimiter;
import com.example.detective.service.AuthService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class AuthRegistrationIntegrationTest {
    private final AuthService authService = mock(AuthService.class);
    private final SessionCookieService cookies = mock(SessionCookieService.class);
    private final AuthAttemptLimiter attempts = mock(AuthAttemptLimiter.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, cookies, attempts))
                .setControllerAdvice(new ApiExceptionHandler())
                .setCustomArgumentResolvers(new NullAuthenticationResolver())
                .build();
    }

    @Test
    void registersAPlayerAndReturnsCreated() throws Exception {
        AuthResponse response = new AuthResponse(
                Instant.parse("2030-01-01T00:00:00Z"), UUID.randomUUID(),
                "player@example.com", "Player", false, false, false
        );
        when(authService.register(any(RegisterRequest.class), isNull(), isNull()))
                .thenReturn(new AuthService.IssuedSession("raw-token", Duration.ofDays(30), response));
        when(cookies.header("raw-token", Duration.ofDays(30))).thenReturn("detective_session=raw-token");

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"player@example.com","displayName":"Player","password":"strong-password"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string(HttpHeaders.SET_COOKIE, "detective_session=raw-token"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.creatorActivated").value(false));

        verify(authService).register(any(RegisterRequest.class), isNull(), isNull());
    }

    @Test
    void rejectsInvalidRegistrationFields() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","displayName":"","password":"short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void returnsConflictForAnExistingEmail() throws Exception {
        when(authService.register(any(RegisterRequest.class), isNull(), isNull())).thenThrow(
                new ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "An account with this email already exists."
                )
        );

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"player@example.com","displayName":"Player","password":"strong-password"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account with this email already exists."));
    }

    private static final class NullAuthenticationResolver implements HandlerMethodArgumentResolver {
        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(
                    org.springframework.security.core.annotation.AuthenticationPrincipal.class
            );
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory
        ) {
            return null;
        }
    }
}
