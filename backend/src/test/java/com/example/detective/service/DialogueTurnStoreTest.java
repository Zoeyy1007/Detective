package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.exception.DialogueTurnConflictException;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.game.RuleEngine;
import com.example.detective.llm.LlmRequest;
import com.example.detective.llm.LlmResponse;
import com.example.detective.llm.DialogueLlmRequestFactory;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.DialogueTurn;
import com.example.detective.model.DialogueTurnStatus;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.StoryVersion;
import com.example.detective.prompt.DisclosurePolicy;
import com.example.detective.prompt.AuthorizedPromptContext;
import com.example.detective.prompt.DialogueResponseContract;
import com.example.detective.prompt.ConversationMemory;
import com.example.detective.prompt.PromptContextAssembler;
import com.example.detective.prompt.PromptRenderer;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.DialogueTurnRepository;
import com.example.detective.repository.DialogueTurnAttemptRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.MessageRepository;
import com.example.detective.repository.SessionFactRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class DialogueTurnStoreTest {
    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final CharacterRepository characters = mock(CharacterRepository.class);
    private final CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
    private final SessionFactRepository sessionFacts = mock(SessionFactRepository.class);
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationSummaryRepository summaries = mock(ConversationSummaryRepository.class);
    private final DialogueTurnRepository turns = mock(DialogueTurnRepository.class);
    private final DialogueTurnAttemptRepository attempts = mock(DialogueTurnAttemptRepository.class);
    private final PresentedEvidenceService presentedEvidence = mock(PresentedEvidenceService.class);
    private final DisclosurePolicy disclosure = mock(DisclosurePolicy.class);
    private final PromptContextAssembler contextAssembler = mock(PromptContextAssembler.class);
    private final PromptRenderer promptRenderer = mock(PromptRenderer.class);
    private final DialogueLlmRequestFactory requestFactory = new DialogueLlmRequestFactory(new LlmProperties());
    private final EvidenceRetrievalService evidenceRetrieval = mock(EvidenceRetrievalService.class);
    private final InterviewRetrievalService interviewRetrieval = mock(InterviewRetrievalService.class);
    private final ConversationMemoryService memory = mock(ConversationMemoryService.class);
    private final RuleEngine rules = mock(RuleEngine.class);
    private final GameEventRecorder events = mock(GameEventRecorder.class);
    private final GameStateSnapshotFactory stateFactory = mock(GameStateSnapshotFactory.class);
    private final ConditionEvaluator conditionEvaluator = mock(ConditionEvaluator.class);
    private final GameSessionService gameService = mock(GameSessionService.class);
    private final DialogueTurnStore store = new DialogueTurnStore(
            sessions, characters, characterFacts, sessionFacts, conversations, messages, summaries,
            turns, attempts, presentedEvidence, disclosure, contextAssembler, promptRenderer, requestFactory,
            evidenceRetrieval, interviewRetrieval, memory, rules, events, stateFactory, conditionEvaluator,
            gameService, new LlmProperties()
    );

    @Test
    void rejectsDialogueForAnUnavailableCharacter() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        activeSession(gameId, playerId);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        when(character.getKey()).thenReturn("historical-victim");
        when(character.isDialogueAvailable()).thenReturn(false);
        when(characters.findByStoryVersion_IdAndKey(any(), eq("historical-victim")))
                .thenReturn(Optional.of(character));

        assertThatThrownBy(() -> store.prepare(
                gameId, "historical-victim", "Can you hear me?", null, UUID.randomUUID(), playerId
        )).isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("unavailable for dialogue");
    }

    @Test
    void rejectsAPendingTurnAnywhereInTheSameGameBeforeCallingTheModelPipeline() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        GameSession session = activeSession(gameId, playerId);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        Conversation conversation = mock(Conversation.class);
        DialogueTurn pending = mock(DialogueTurn.class);
        when(characters.findByStoryVersion_IdAndKey(any(), any())).thenReturn(Optional.of(character));
        when(character.isDialogueAvailable()).thenReturn(true);
        when(character.getId()).thenReturn(UUID.randomUUID());
        when(conversations.findByGameSession_IdAndCharacter_Id(gameId, character.getId()))
                .thenReturn(Optional.of(conversation));
        when(conversation.getId()).thenReturn(UUID.randomUUID());
        when(turns.findByGameSession_IdAndClientTurnId(eq(gameId), any())).thenReturn(Optional.empty());
        when(turns.findFirstByGameSession_IdAndStatus(gameId, DialogueTurnStatus.PENDING))
                .thenReturn(Optional.of(pending));
        when(pending.isExpired(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> store.prepare(
                gameId, "witness", "question", null, UUID.randomUUID(), playerId
        )).isInstanceOfSatisfying(DialogueTurnConflictException.class, error ->
                assertThat(error.getCode()).isEqualTo("GAME_TURN_IN_FLIGHT"));
    }

    @Test
    void refusesToRetryAFailedTurnAfterNewerConversationMessages() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        activeSession(gameId, playerId);
        DialogueTurn failed = mock(DialogueTurn.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        Conversation conversation = mock(Conversation.class);
        Message original = mock(Message.class);
        Message newer = mock(Message.class);
        UUID conversationId = UUID.randomUUID();
        when(turns.findByGameSession_IdAndClientTurnId(eq(gameId), any())).thenReturn(Optional.of(failed));
        when(failed.getCharacter()).thenReturn(character);
        when(character.getKey()).thenReturn("witness");
        when(character.isDialogueAvailable()).thenReturn(true);
        when(failed.getPlayerMessage()).thenReturn(original);
        when(original.getContent()).thenReturn("question");
        when(original.getId()).thenReturn(UUID.randomUUID());
        when(failed.getConversation()).thenReturn(conversation);
        when(conversation.getId()).thenReturn(conversationId);
        when(newer.getId()).thenReturn(UUID.randomUUID());
        when(messages.findFirstByConversation_IdOrderByCreatedAtDesc(conversationId))
                .thenReturn(Optional.of(newer));

        assertThatThrownBy(() -> store.prepare(
                gameId, "witness", "question", null, UUID.randomUUID(), playerId
        )).isInstanceOfSatisfying(DialogueTurnConflictException.class, error ->
                assertThat(error.getCode()).isEqualTo("TURN_SUPERSEDED"));
    }

    @Test
    void rejectsAResponseFromAnOutdatedGameRevisionAndMarksTheAttemptFailed() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID turnId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        GameSession session = activeSession(gameId, playerId);
        DialogueTurn turn = mock(DialogueTurn.class);
        when(turns.findByIdForUpdate(turnId)).thenReturn(Optional.of(turn));
        when(turn.getGameSession()).thenReturn(session);
        when(turn.matchesAttempt(attemptId)).thenReturn(true);
        when(turn.isPending()).thenReturn(true);
        when(turn.getExpectedContextRevision()).thenReturn(4L);
        when(session.getContextRevision()).thenReturn(5L);
        DialogueTurnStore.PreparedTurn prepared = new DialogueTurnStore.PreparedTurn(
                turnId, attemptId, gameId,
                new LlmRequest(
                        "", List.of(), 100, "reply", Map.of(), "cache", "safety", "low", "v1", Map.of()
                ),
                "fallback", Set.of(), Set.of(), Set.of(), Set.of(), 2.5
        );

        assertThatThrownBy(() -> store.complete(
                prepared, new LlmResponse("answer", Map.of(), "model", 1, 1, 2, 0, 0, "resp_1"),
                false, 3.5, playerId
        )).isInstanceOfSatisfying(DialogueTurnConflictException.class, error ->
                assertThat(error.getCode()).isEqualTo("STALE_CONTEXT"));
        verify(turn).fail(
                org.mockito.ArgumentMatchers.eq("STALE_CONTEXT"), any(),
                org.mockito.ArgumentMatchers.isNull(), any()
        );
    }

    @Test
    void returnsPersistedCacheUsageWhenACompletedTurnIsReplayed() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID turnId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        GameSession session = activeSession(gameId, playerId);
        DialogueTurn turn = mock(DialogueTurn.class);
        Message response = mock(Message.class);
        Conversation conversation = mock(Conversation.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        GameStateResponse state = new GameStateResponse(
                gameId, "story", UUID.randomUUID(), 1, "ACTIVE", false, false,
                0, 0, List.of(), List.of(), List.of(), List.of(), Instant.EPOCH, null, Instant.EPOCH
        );
        UUID conversationId = UUID.randomUUID();
        when(turns.findByIdForUpdate(turnId)).thenReturn(Optional.of(turn));
        when(turn.getGameSession()).thenReturn(session);
        when(turn.matchesAttempt(attemptId)).thenReturn(true);
        when(turn.isPending()).thenReturn(false);
        when(turn.isCompleted()).thenReturn(true);
        when(turn.getCharacterMessage()).thenReturn(response);
        when(turn.getConversation()).thenReturn(conversation);
        when(turn.getRetrievedEvidenceKeys()).thenReturn(List.of());
        when(turn.getTotalTokens()).thenReturn(150);
        when(response.getContent()).thenReturn("answer");
        when(response.getModel()).thenReturn("model");
        when(response.getPromptTokens()).thenReturn(120);
        when(response.getCompletionTokens()).thenReturn(30);
        when(response.getCachedInputTokens()).thenReturn(80);
        when(response.getCacheWriteTokens()).thenReturn(24);
        when(conversation.getId()).thenReturn(conversationId);
        when(conversation.getCharacter()).thenReturn(character);
        when(character.getKey()).thenReturn("witness");
        when(character.getName()).thenReturn("Witness");
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(conversationId)).thenReturn(List.of());
        when(summaries.findFirstByConversation_IdOrderByCreatedAtDesc(conversationId)).thenReturn(Optional.empty());
        when(gameService.getGame(gameId, playerId)).thenReturn(state);
        DialogueTurnStore.PreparedTurn prepared = new DialogueTurnStore.PreparedTurn(
                turnId, attemptId, gameId,
                new LlmRequest(
                        "", List.of(), 100, "reply", Map.of(), "cache", "safety", "low", "v1", Map.of()
                ),
                "fallback", Set.of(), Set.of(), Set.of(), Set.of(), 7.5
        );

        var result = store.complete(
                prepared, new LlmResponse("ignored", Map.of(), "model", 1, 1, 2, 0, 0, "resp_1"),
                false, 19.5, playerId
        );

        assertThat(result.replayed()).isTrue();
        assertThat(result.usage().cacheHitTokens()).isEqualTo(80);
        assertThat(result.usage().cacheMissTokens()).isEqualTo(40);
        assertThat(result.usage().cacheWriteTokens()).isEqualTo(24);
        assertThat(result.providerMs()).isZero();
        assertThat(result.retrievalMs()).isZero();
    }

    @Test
    void usesIndependentTransactionsForPreparationAndCompletion() throws Exception {
        Transactional prepare = DialogueTurnStore.class.getMethod(
                "prepare", UUID.class, String.class, String.class, String.class, UUID.class, UUID.class
        ).getAnnotation(Transactional.class);
        Transactional complete = DialogueTurnStore.class.getMethod(
                "complete", DialogueTurnStore.PreparedTurn.class, LlmResponse.class,
                boolean.class, double.class, UUID.class
        ).getAnnotation(Transactional.class);

        assertThat(prepare.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(complete.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(complete.noRollbackFor()).contains(DialogueTurnConflictException.class);
    }

    @Test
    void allowsOnlyFactsMarkedRevealableInTheCompiledContext() {
        AuthorizedPromptContext.CharacterContext context = new AuthorizedPromptContext.CharacterContext(
                "", AuthorizedPromptContext.WorldContext.empty(), "",
                new AuthorizedPromptContext.Persona("Witness", "WITNESS", "", "", ""),
                List.of(
                        new AuthorizedPromptContext.FactEntry(
                                "public-fact", "Public", "", AuthorizedPromptContext.FactScope.PUBLIC, true, false
                        ),
                        new AuthorizedPromptContext.FactEntry(
                                "sealed-fact", "Sealed", "", AuthorizedPromptContext.FactScope.PERSONAL, false, true
                        )
                ),
                List.of(), null, List.of(), List.of(),
                ConversationMemory.empty(), List.of()
        );

        assertThat(store.allowedFactKeys(context)).containsExactly("public-fact");
    }

    @Test
    void confessionRequiresCulpritIntentConditionAndExplicitAdmission() {
        GameSession session = mock(GameSession.class);
        StoryVersion version = mock(StoryVersion.class);
        DetectiveCharacter culprit = mock(DetectiveCharacter.class);
        Map<String, Object> condition = Map.of(
                "type", "EVIDENCE_DISCOVERED", "evidenceKey", "decisive-evidence"
        );
        when(session.getStoryVersion()).thenReturn(version);
        when(version.getSolution()).thenReturn(Map.of(
                "culpritRoleId", "culprit",
                "victimAliases", List.of("victim"),
                "confessionVerbs", List.of("killed"),
                "confessionCondition", condition
        ));
        when(culprit.getKey()).thenReturn("culprit");
        when(conditionEvaluator.isSupported(condition)).thenReturn(true);
        when(conditionEvaluator.matches(eq(condition), any(), any())).thenReturn(true);
        when(stateFactory.load(session)).thenReturn(new com.example.detective.game.GameState(
                session, Set.of(), Set.of("decisive-evidence"), Set.of()
        ));
        DialogueResponseContract.DialogueResponse confession = new DialogueResponseContract.DialogueResponse(
                "I killed the victim.", List.of(), List.of(), "CONFESS",
                DialogueResponseContract.MemoryDelta.empty()
        );

        assertThat(store.isExplicitConfession(session, culprit, confession, confession.reply())).isTrue();
        assertThat(store.isExplicitConfession(
                session, culprit,
                new DialogueResponseContract.DialogueResponse(
                        confession.reply(), List.of(), List.of(), "ANSWER",
                        DialogueResponseContract.MemoryDelta.empty()
                ),
                confession.reply()
        )).isFalse();

        when(conditionEvaluator.matches(eq(condition), any(), any())).thenReturn(false);
        assertThat(store.isExplicitConfession(session, culprit, confession, confession.reply())).isFalse();
    }

    private GameSession activeSession(UUID gameId, UUID playerId) {
        GameSession session = mock(GameSession.class);
        StoryVersion version = mock(StoryVersion.class);
        when(session.getId()).thenReturn(gameId);
        when(session.isActive()).thenReturn(true);
        when(session.getStoryVersion()).thenReturn(version);
        when(version.getId()).thenReturn(UUID.randomUUID());
        when(sessions.findByIdForUpdateAndPlayerId(gameId, playerId)).thenReturn(Optional.of(session));
        return session;
    }
}
