package com.example.detective.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.detective.dto.AuthResponse;
import com.example.detective.dto.RegisterRequest;
import com.example.detective.exception.ApiExceptionHandler;
import com.example.detective.service.AuthService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class AuthRegistrationIntegrationTest {
    private final AuthService authService = mock(AuthService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void registersAPlayerAndReturnsCreated() throws Exception {
        when(authService.register(any(RegisterRequest.class))).thenReturn(new AuthResponse(
                "raw-token", Instant.parse("2030-01-01T00:00:00Z"), UUID.randomUUID(),
                "player@example.com", "Player", false, false
        ));

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"player@example.com","displayName":"Player","password":"strong-password"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("raw-token"))
                .andExpect(jsonPath("$.creatorActivated").value(false));

        verify(authService).register(any(RegisterRequest.class));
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
        when(authService.register(any(RegisterRequest.class))).thenThrow(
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
}
