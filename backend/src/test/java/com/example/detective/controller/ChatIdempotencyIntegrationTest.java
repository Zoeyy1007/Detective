package com.example.detective.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.detective.dto.ChatResponse;
import com.example.detective.exception.ApiExceptionHandler;
import com.example.detective.service.ChatService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class ChatIdempotencyIntegrationTest {
    private MockMvc mvc;
    private final ChatService chatService = org.mockito.Mockito.mock(ChatService.class);
    private final UUID playerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ChatController(chatService))
                .setControllerAdvice(new ApiExceptionHandler())
                .setCustomArgumentResolvers(new PlayerArgumentResolver(playerId))
                .build();
    }

    @Test
    void repeatedHttpRequestPreservesTheClientTurnIdAndReturnsReplayState() throws Exception {
        UUID gameId = UUID.randomUUID();
        UUID clientTurnId = UUID.randomUUID();
        UUID turnId = UUID.randomUUID();
        ChatResponse first = response(turnId, clientTurnId, false);
        ChatResponse replay = response(turnId, clientTurnId, true);
        when(chatService.send(gameId, "witness", "Question", null, clientTurnId, playerId))
                .thenReturn(first, replay);
        String body = """
                {"message":"Question","clientTurnId":"%s"}
                """.formatted(clientTurnId);
        String endpoint = "/api/games/" + gameId + "/characters/witness/messages";

        mvc.perform(post(endpoint).contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientTurnId").value(clientTurnId.toString()))
                .andExpect(jsonPath("$.replayed").value(false));
        mvc.perform(post(endpoint).contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnId").value(turnId.toString()))
                .andExpect(jsonPath("$.replayed").value(true));

        verify(chatService, org.mockito.Mockito.times(2))
                .send(gameId, "witness", "Question", null, clientTurnId, playerId);
    }

    @Test
    void malformedTurnIdsReturnTheStructuredInvalidRequestContract() throws Exception {
        UUID gameId = UUID.randomUUID();

        mvc.perform(post("/api/games/" + gameId + "/characters/witness/messages")
                        .contentType("application/json")
                        .content("""
                                {"message":"Question","clientTurnId":"not-a-uuid"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message")
                        .value("The request body is malformed or contains an invalid value."));
    }

    private ChatResponse response(UUID turnId, UUID clientTurnId, boolean replayed) {
        return new ChatResponse(
                turnId, clientTurnId, replayed, "Answer", false, false, false,
                null, 0, 0, List.of(), null, null
        );
    }

    private record PlayerArgumentResolver(UUID playerId) implements HandlerMethodArgumentResolver {
        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.getParameterType().equals(com.example.detective.security.AuthenticatedUser.class);
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory
        ) {
            return new com.example.detective.security.AuthenticatedUser(
                    playerId, "player@example.test", "Player", false, false, false
            );
        }
    }
}
