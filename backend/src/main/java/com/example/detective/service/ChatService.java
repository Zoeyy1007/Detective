package com.example.detective.service;

import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ConversationMessageResponse;
import com.example.detective.dto.ConversationResponse;
import com.example.detective.dto.DialogueTurnStatusResponse;
import com.example.detective.dto.ImportConversationsRequest;
import com.example.detective.exception.DialogueFailure;
import com.example.detective.exception.DialogueCompletionException;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.llm.LlmClient;
import com.example.detective.llm.LlmResponse;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.prompt.DialogueResponseContract;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.MessageRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChatService.class);
    private final GameSessionRepository gameSessionRepository;
    private final CharacterRepository characterRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final GameEventRecorder eventRecorder;
    private final DialogueTurnStore dialogueTurnStore;
    private final LlmClient llmClient;

    public ChatService(
            GameSessionRepository gameSessionRepository,
            CharacterRepository characterRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            GameEventRecorder eventRecorder,
            DialogueTurnStore dialogueTurnStore,
            LlmClient llmClient
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.characterRepository = characterRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.eventRecorder = eventRecorder;
        this.dialogueTurnStore = dialogueTurnStore;
        this.llmClient = llmClient;
    }

    public ChatResponse send(
            UUID gameId,
            String characterKey,
            String rawMessage,
            String presentedEvidenceKey,
            UUID clientTurnId,
            UUID playerId
    ) {
        DialogueTurnStore.PrepareResult result = dialogueTurnStore.prepare(
                gameId, characterKey, rawMessage, presentedEvidenceKey, clientTurnId, playerId
        );
        if (result.isReplay()) return result.replayedResponse();

        DialogueTurnStore.PreparedTurn turn = result.pending();
        try {
            boolean demo = !llmClient.isAvailable();
            double providerMs = 0;
            LlmResponse generated;
            if (demo) {
                generated = demoResponse(turn.demoReply());
            } else {
                long startedAt = System.nanoTime();
                generated = llmClient.generate(turn.request());
                providerMs = elapsedMilliseconds(startedAt);
            }
            return dialogueTurnStore.complete(turn, generated, demo, providerMs, playerId);
        } catch (RuntimeException exception) {
            DialogueFailure failure = DialogueFailure.from(exception);
            LOGGER.error(
                    "dialogue_turn_failed turnId={} attemptId={} errorId={} code={}",
                    turn.turnId(), turn.attemptId(), failure.errorId(), failure.code(), exception
            );
            try {
                dialogueTurnStore.fail(
                        turn.turnId(), turn.attemptId(), failure.code(), failure.publicMessage(), failure.errorId()
                );
            } catch (RuntimeException persistenceFailure) {
                LOGGER.error(
                        "dialogue_turn_failure_persistence_failed turnId={} attemptId={} errorId={}",
                        turn.turnId(), turn.attemptId(), failure.errorId(), persistenceFailure
                );
                exception.addSuppressed(persistenceFailure);
            }
            if ("COMPLETION_ERROR".equals(failure.code())) {
                throw new DialogueCompletionException(failure.errorId(), exception);
            }
            throw exception;
        }
    }

    private double elapsedMilliseconds(long startedAt) {
        return Math.max(0, System.nanoTime() - startedAt) / 1_000_000.0;
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversation(UUID gameId, String characterKey, UUID playerId) {
        GameSession session = findSession(gameId, playerId);
        DetectiveCharacter character = requireCharacter(session, characterKey);
        Conversation conversation = conversationRepository
                .findByGameSession_IdAndCharacter_Id(session.getId(), character.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conversation not found for character: " + characterKey
                ));
        return toConversation(conversation);
    }

    public DialogueTurnStatusResponse getTurnStatus(UUID gameId, UUID clientTurnId, UUID playerId) {
        return dialogueTurnStore.getStatus(gameId, clientTurnId, playerId);
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> listConversations(UUID gameId, UUID playerId) {
        findSession(gameId, playerId);
        return conversationRepository.findAllByGameSession_IdOrderByStartedAtAsc(gameId).stream()
                .filter(conversation -> conversation.getCharacter().isDialogueAvailable())
                .map(this::toConversation)
                .toList();
    }

    @Transactional
    public List<ConversationResponse> importConversations(
            UUID gameId, ImportConversationsRequest request, UUID playerId
    ) {
        GameSession session = lockedSession(gameId, playerId);
        if (!conversationRepository.findAllByGameSession_IdOrderByStartedAtAsc(gameId).isEmpty()) {
            return listConversations(gameId, playerId);
        }
        if (request == null || request.conversations() == null || request.conversations().isEmpty()) {
            return List.of();
        }
        for (ImportConversationsRequest.ConversationImport imported : request.conversations()) {
            DetectiveCharacter character = requireCharacter(session, imported.characterId());
            Conversation conversation = findOrCreateConversation(session, character);
            if (imported.messages() == null) continue;
            for (ImportConversationsRequest.MessageImport message : imported.messages()) {
                String content = message.content() == null ? "" : message.content().trim();
                if (content.isBlank() || content.equals(character.getOpeningMessage())) continue;
                String role = "user".equalsIgnoreCase(message.role()) ? "PLAYER" : "CHARACTER";
                messageRepository.save(new Message(
                        conversation, role, content, Map.of("imported", true), "browser-import", 0, 0
                ));
            }
        }
        eventRecorder.record(session, "CONVERSATIONS_IMPORTED", Map.of(
                "conversationCount", request.conversations().size()
        ), Instant.now());
        session.advanceContextRevision();
        return listConversations(gameId, playerId);
    }

    private LlmResponse demoResponse(String reply) {
        Map<String, Object> structured = new DialogueResponseContract.DialogueResponse(
                reply, List.of(), List.of(), "ANSWER", DialogueResponseContract.MemoryDelta.empty()
        ).toMap();
        return new LlmResponse(reply, structured, "local-demo", 0, 0, 0, 0, 0, null);
    }

    private Conversation findOrCreateConversation(GameSession session, DetectiveCharacter character) {
        return conversationRepository.findByGameSession_IdAndCharacter_Id(session.getId(), character.getId())
                .orElseGet(() -> createConversation(session, character));
    }

    private Conversation createConversation(GameSession session, DetectiveCharacter character) {
        Conversation created = conversationRepository.save(new Conversation(session, character));
        if (character.getOpeningMessage() != null && !character.getOpeningMessage().isBlank()) {
            messageRepository.save(new Message(
                    created, "CHARACTER", character.getOpeningMessage(),
                    Map.of("opening", true), "story", 0, 0
            ));
        }
        return created;
    }

    private ConversationResponse toConversation(Conversation conversation) {
        List<ConversationMessageResponse> messages = messageRepository
                .findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId()).stream()
                .map(item -> new ConversationMessageResponse(
                        item.getId(), item.getRole(), item.getContent(), presentedEvidenceKey(item),
                        item.getStructuredResponse(), item.getModel(), item.getPromptTokens(),
                        item.getCompletionTokens(), item.getCreatedAt()
                )).toList();
        Map<String, Object> summary = summaryRepository
                .findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .map(ConversationSummary::getSummary).orElse(Map.of());
        return new ConversationResponse(
                conversation.getId(), conversation.getCharacter().getKey(), conversation.getCharacter().getName(),
                conversation.getStatus(), messages, summary
        );
    }

    private GameSession lockedSession(UUID gameId, UUID playerId) {
        return gameSessionRepository.findByIdForUpdateAndPlayerId(gameId, playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Game session not found: " + gameId));
    }

    private GameSession findSession(UUID gameId, UUID playerId) {
        return gameSessionRepository.findByIdAndPlayer_Id(gameId, playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Game session not found: " + gameId));
    }

    private DetectiveCharacter requireCharacter(GameSession session, String characterKey) {
        DetectiveCharacter character = characterRepository
                .findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), characterKey)
                .orElseThrow(() -> new InvalidGameCommandException(
                        "Character does not belong to this game: " + characterKey
                ));
        if (!character.isDialogueAvailable()) {
            throw new InvalidGameCommandException("Character is unavailable for dialogue: " + characterKey);
        }
        return character;
    }

    private List<String> stringList(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        return values.stream().map(String::valueOf).toList();
    }

    private String presentedEvidenceKey(Message message) {
        Object current = message.getInputContext().get("presentedEvidenceKey");
        if (current instanceof String value && !value.isBlank()) return value;
        List<String> legacy = stringList(message.getInputContext().get("presentedEvidenceKeys"));
        return legacy.isEmpty() ? null : legacy.getFirst();
    }
}
