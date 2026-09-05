package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ImportConversationsRequest;
import com.example.detective.exception.LlmProviderException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.llm.LlmClient;
import com.example.detective.llm.LlmRequest;
import com.example.detective.llm.LlmResponse;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.GameSession;
import com.example.detective.model.StoryVersion;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.MessageRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

class ChatServiceTest {
    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final CharacterRepository characters = mock(CharacterRepository.class);
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationSummaryRepository summaries = mock(ConversationSummaryRepository.class);
    private final GameEventRecorder events = mock(GameEventRecorder.class);
    private final DialogueTurnStore turns = mock(DialogueTurnStore.class);
    private final LlmClient llm = mock(LlmClient.class);
    private final ChatService service = new ChatService(
            sessions, characters, conversations, messages, summaries, events, turns, llm
    );

    @Test
    void providerCallIsNotWrappedByTheChatServiceTransaction() throws Exception {
        assertThat(ChatService.class.getMethod(
                "send", UUID.class, String.class, String.class, String.class, UUID.class, UUID.class
        ).getAnnotation(Transactional.class)).isNull();
    }

    @Test
    void returnsCompletedIdempotentTurnWithoutCallingProviderAgain() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID clientTurnId = UUID.randomUUID();
        ChatResponse replay = new ChatResponse(
                UUID.randomUUID(), clientTurnId, true, "reply", false, false, false,
                null, 0, 0, List.of(), null, null
        );
        when(turns.prepare(gameId, "witness", "question", null, clientTurnId, playerId))
                .thenReturn(DialogueTurnStore.PrepareResult.replayed(replay));

        assertThat(service.send(gameId, "witness", "question", null, clientTurnId, playerId))
                .isSameAs(replay);

        verify(llm, never()).generate(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void marksPendingTurnFailedWhenProviderCallFails() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID clientTurnId = UUID.randomUUID();
        UUID turnId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        LlmRequest request = new LlmRequest(
                "policy", List.of(), 100, "reply", Map.of(), "cache", "safety", "low", "v1", Map.of()
        );
        DialogueTurnStore.PreparedTurn pending = new DialogueTurnStore.PreparedTurn(
                turnId, attemptId, gameId, request, "fallback", Set.of(), Set.of(), Set.of(), Set.of(), 0
        );
        when(turns.prepare(gameId, "witness", "question", null, clientTurnId, playerId))
                .thenReturn(DialogueTurnStore.PrepareResult.pending(pending));
        when(llm.isAvailable()).thenReturn(true);
        LlmProviderException failure = new LlmProviderException("provider unavailable");
        when(llm.generate(request)).thenThrow(failure);

        assertThatThrownBy(() -> service.send(
                gameId, "witness", "question", null, clientTurnId, playerId
        )).isSameAs(failure);

        verify(turns).fail(
                turnId, attemptId, "LLM_PROVIDER_ERROR",
                "The language-model provider could not complete the request.", failure.getErrorId()
        );
        verify(turns, never()).complete(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(LlmResponse.class),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @Test
    void passesMeasuredProviderTimeToTurnCompletion() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID clientTurnId = UUID.randomUUID();
        LlmRequest request = new LlmRequest(
                "policy", List.of(), 100, "reply", Map.of(), "cache", "safety", "low", "v1", Map.of()
        );
        DialogueTurnStore.PreparedTurn pending = new DialogueTurnStore.PreparedTurn(
                UUID.randomUUID(), UUID.randomUUID(), gameId, request, "fallback",
                Set.of(), Set.of(), Set.of(), Set.of(), 4.25
        );
        LlmResponse generated = new LlmResponse(
                "answer", Map.of(), "model", 1, 1, 2, 0, 0, "resp_1"
        );
        ChatResponse completed = new ChatResponse(
                pending.turnId(), clientTurnId, false, "answer", false, false, false,
                null, 0, 4.25, List.of(), null, null
        );
        when(turns.prepare(gameId, "witness", "question", null, clientTurnId, playerId))
                .thenReturn(DialogueTurnStore.PrepareResult.pending(pending));
        when(llm.isAvailable()).thenReturn(true);
        when(llm.generate(request)).thenReturn(generated);
        when(turns.complete(
                org.mockito.ArgumentMatchers.eq(pending),
                org.mockito.ArgumentMatchers.eq(generated),
                org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.eq(playerId)
        )).thenReturn(completed);

        assertThat(service.send(gameId, "witness", "question", null, clientTurnId, playerId))
                .isSameAs(completed);

        verify(turns).complete(
                org.mockito.ArgumentMatchers.eq(pending),
                org.mockito.ArgumentMatchers.eq(generated),
                org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.doubleThat(value -> value > 0),
                org.mockito.ArgumentMatchers.eq(playerId)
        );
    }

    @Test
    void conversationReadDoesNotCreateMissingConversation() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID storyVersionId = UUID.randomUUID();
        UUID characterId = UUID.randomUUID();
        GameSession session = mock(GameSession.class);
        StoryVersion storyVersion = mock(StoryVersion.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        when(sessions.findByIdForUpdateAndPlayerId(gameId, playerId)).thenReturn(Optional.of(session));
        when(session.getId()).thenReturn(gameId);
        when(session.getStoryVersion()).thenReturn(storyVersion);
        when(storyVersion.getId()).thenReturn(storyVersionId);
        when(characters.findByStoryVersion_IdAndKey(storyVersionId, "witness"))
                .thenReturn(Optional.of(character));
        when(character.getId()).thenReturn(characterId);
        when(character.getKey()).thenReturn("witness");
        when(character.getName()).thenReturn("Witness");
        when(character.getOpeningMessage()).thenReturn("What do you want to know?");
        when(conversations.findByGameSession_IdAndCharacter_Id(gameId, characterId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getConversation(gameId, "witness", playerId))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(session, never()).advanceContextRevision();
        verify(messages, never()).save(any(com.example.detective.model.Message.class));
    }

    @Test
    void emptyConversationImportDoesNotAdvanceContextRevision() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        GameSession session = mock(GameSession.class);
        when(sessions.findByIdForUpdateAndPlayerId(gameId, playerId)).thenReturn(Optional.of(session));
        when(conversations.findAllByGameSession_IdOrderByStartedAtAsc(gameId)).thenReturn(List.of());

        assertThat(service.importConversations(
                gameId, new ImportConversationsRequest(List.of()), playerId
        )).isEmpty();

        verify(session, never()).advanceContextRevision();
        verify(events, never()).record(any(), any(), any(), any());
    }
}
