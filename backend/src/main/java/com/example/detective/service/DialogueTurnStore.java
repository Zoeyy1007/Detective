package com.example.detective.service;

import com.example.detective.config.LlmProperties;
import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ConversationMessageResponse;
import com.example.detective.dto.ConversationResponse;
import com.example.detective.dto.DialogueTurnStatusResponse;
import com.example.detective.dto.DialogueTurnAttemptResponse;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.dto.LlmUsageResponse;
import com.example.detective.exception.DialogueTurnConflictException;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameEvent;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.game.RuleEngine;
import com.example.detective.llm.DialogueLlmRequestFactory;
import com.example.detective.llm.LlmRequest;
import com.example.detective.llm.LlmResponse;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.DialogueTurn;
import com.example.detective.model.DialogueTurnAttempt;
import com.example.detective.model.DialogueTurnStatus;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionFact;
import com.example.detective.prompt.AuthorizedPromptContext;
import com.example.detective.prompt.DialogueMode;
import com.example.detective.prompt.DialogueResponseContract;
import com.example.detective.prompt.DisclosurePolicy;
import com.example.detective.prompt.PromptContextAssembler;
import com.example.detective.prompt.PromptDiagnostics;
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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DialogueTurnStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(DialogueTurnStore.class);
    private static final Pattern FIRST_PERSON = Pattern.compile("\\b(i|i'm|i did|i was|i killed|i murdered)\\b");
    private static final Pattern DENIAL = Pattern.compile("\\b(did not|didn't|never|would not|wouldn't)\\b");

    private final GameSessionRepository gameSessionRepository;
    private final CharacterRepository characterRepository;
    private final CharacterFactRepository characterFactRepository;
    private final SessionFactRepository sessionFactRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final DialogueTurnRepository dialogueTurnRepository;
    private final DialogueTurnAttemptRepository attemptRepository;
    private final PresentedEvidenceService presentedEvidenceService;
    private final DisclosurePolicy disclosurePolicy;
    private final PromptContextAssembler promptContextAssembler;
    private final PromptRenderer promptRenderer;
    private final DialogueLlmRequestFactory requestFactory;
    private final EvidenceRetrievalService evidenceRetrievalService;
    private final InterviewRetrievalService interviewRetrievalService;
    private final ConversationMemoryService conversationMemoryService;
    private final RuleEngine ruleEngine;
    private final GameEventRecorder eventRecorder;
    private final GameStateSnapshotFactory stateFactory;
    private final ConditionEvaluator conditionEvaluator;
    private final GameSessionService gameSessionService;
    private final Duration turnLease;

    public DialogueTurnStore(
            GameSessionRepository gameSessionRepository,
            CharacterRepository characterRepository,
            CharacterFactRepository characterFactRepository,
            SessionFactRepository sessionFactRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            DialogueTurnRepository dialogueTurnRepository,
            DialogueTurnAttemptRepository attemptRepository,
            PresentedEvidenceService presentedEvidenceService,
            DisclosurePolicy disclosurePolicy,
            PromptContextAssembler promptContextAssembler,
            PromptRenderer promptRenderer,
            DialogueLlmRequestFactory requestFactory,
            EvidenceRetrievalService evidenceRetrievalService,
            InterviewRetrievalService interviewRetrievalService,
            ConversationMemoryService conversationMemoryService,
            RuleEngine ruleEngine,
            GameEventRecorder eventRecorder,
            GameStateSnapshotFactory stateFactory,
            ConditionEvaluator conditionEvaluator,
            GameSessionService gameSessionService,
            LlmProperties properties
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.characterRepository = characterRepository;
        this.characterFactRepository = characterFactRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.dialogueTurnRepository = dialogueTurnRepository;
        this.attemptRepository = attemptRepository;
        this.presentedEvidenceService = presentedEvidenceService;
        this.disclosurePolicy = disclosurePolicy;
        this.promptContextAssembler = promptContextAssembler;
        this.promptRenderer = promptRenderer;
        this.requestFactory = requestFactory;
        this.evidenceRetrievalService = evidenceRetrievalService;
        this.interviewRetrievalService = interviewRetrievalService;
        this.conversationMemoryService = conversationMemoryService;
        this.ruleEngine = ruleEngine;
        this.eventRecorder = eventRecorder;
        this.stateFactory = stateFactory;
        this.conditionEvaluator = conditionEvaluator;
        this.gameSessionService = gameSessionService;
        this.turnLease = Duration.ofSeconds(Math.max(1, properties.getTurnLeaseSeconds()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PrepareResult prepare(
            UUID gameId,
            String characterKey,
            String rawMessage,
            String presentedEvidenceKey,
            UUID clientTurnId,
            UUID playerId
    ) {
        GameSession session = lockedSession(gameId, playerId);
        if (!session.isActive()) {
            throw new InvalidGameCommandException("Only an active game can accept interview messages.");
        }
        String playerText = rawMessage.trim();
        String evidenceKey = normalize(presentedEvidenceKey);
        Instant now = Instant.now();
        DialogueTurn existing = dialogueTurnRepository
                .findByGameSession_IdAndClientTurnId(gameId, clientTurnId)
                .orElse(null);
        if (existing != null) {
            validateRetry(existing, characterKey, playerText, evidenceKey);
            requireDialogueAvailable(existing.getCharacter());
            if (existing.isCompleted()) {
                return PrepareResult.replayed(toResponse(existing, playerId, true));
            }
            if (existing.isPending() && !existing.isExpired(now, turnLease)) {
                throw conflict("TURN_IN_FLIGHT", existing,
                        "This dialogue turn is already being processed.");
            }
            if (existing.isPending()) {
                failAttempt(existing, "TURN_EXPIRED", "The previous processing attempt expired.", null, now);
            }
            return PrepareResult.pending(prepareRetry(existing, session, playerText, now));
        }

        DetectiveCharacter character = requireCharacter(session, characterKey);
        Conversation conversation = findOrCreateConversation(session, character);
        DialogueTurn pending = dialogueTurnRepository
                .findFirstByGameSession_IdAndStatus(gameId, DialogueTurnStatus.PENDING)
                .orElse(null);
        if (pending != null && !pending.isExpired(now, turnLease)) {
            throw conflict("GAME_TURN_IN_FLIGHT", pending,
                    "Another dialogue turn is already being processed for this game.");
        }
        if (pending != null) {
            failAttempt(pending, "TURN_EXPIRED", "The previous processing attempt expired.", null, now);
            dialogueTurnRepository.save(pending);
        }
        PreparedData data = prepareData(session, character, conversation, playerText, evidenceKey);
        Message playerMessage = messageRepository.save(new Message(
                conversation, "PLAYER", playerText, data.inputContext(), Map.of(), null, null, null
        ));
        presentedEvidenceService.record(conversation, data.presentation().currentEvidence(), playerMessage);
        PreparedData rendered = render(data, session, character, conversation);
        playerMessage.replaceInputContext(rendered.inputContext());
        messageRepository.save(playerMessage);
        DialogueTurn turn = dialogueTurnRepository.save(new DialogueTurn(
                session,
                conversation,
                character,
                playerMessage,
                clientTurnId,
                session.getContextRevision(),
                evidenceKey,
                rendered.retrievedEvidence(),
                UUID.randomUUID(),
                now
        ));
        attemptRepository.save(new DialogueTurnAttempt(turn));
        return PrepareResult.pending(toPreparedTurn(turn, rendered, gameId));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = DialogueTurnConflictException.class)
    public ChatResponse complete(
            PreparedTurn prepared, LlmResponse generated, boolean demo, double providerMs, UUID playerId
    ) {
        GameSession session = lockedSession(prepared.gameId(), playerId);
        DialogueTurn turn = dialogueTurnRepository.findByIdForUpdate(prepared.turnId())
                .orElseThrow(() -> new ResourceNotFoundException("Dialogue turn not found: " + prepared.turnId()));
        if (!turn.getGameSession().getId().equals(session.getId())) {
            throw new ResourceNotFoundException("Dialogue turn not found: " + prepared.turnId());
        }
        if (!turn.matchesAttempt(prepared.attemptId())) {
            throw conflict("ATTEMPT_SUPERSEDED", turn,
                    "A newer processing attempt has replaced this response.");
        }
        if (!turn.isPending()) {
            if (turn.isCompleted()) return toResponse(turn, playerId, true);
            throw conflict("TURN_FAILED", turn, "This dialogue turn is no longer pending.");
        }
        if (session.getContextRevision() != turn.getExpectedContextRevision()) {
            failAttempt(
                    turn, "STALE_CONTEXT",
                    "The game state changed while the reply was being generated.", null, Instant.now()
            );
            throw conflict("STALE_CONTEXT", turn,
                    "The game state changed while the reply was being generated. Retry the turn.");
        }

        DialogueResponseContract.DialogueResponse modelResponse = DialogueResponseContract
                .parse(generated.structuredOutput(), generated.text())
                .validate(prepared.allowedFactKeys(), prepared.allowedSourceIds());
        DetectiveCharacter character = turn.getCharacter();
        String reply = modelResponse.reply();
        if (reply.isBlank()) {
            reply = fallbackReply(character);
        }
        if (!reply.equals(modelResponse.reply())) {
            modelResponse = new DialogueResponseContract.DialogueResponse(
                    reply, modelResponse.facts(), modelResponse.referencedSourceIds(),
                    modelResponse.intent(), modelResponse.memoryDelta()
            );
        }
        Instant now = Instant.now();
        List<String> discoveredFacts = validateAndRecordFacts(
                session, character, prepared.revealableFactKeys(), modelResponse.facts(), now
        );
        Message characterMessage = messageRepository.save(new Message(
                turn.getConversation(), "CHARACTER", reply, Map.of(), modelResponse.toMap(), generated.model(),
                generated.promptTokens(), generated.completionTokens(),
                generated.cachedInputTokens(), generated.cacheWriteTokens()
        ));
        eventRecorder.record(session, "MESSAGE_PROCESSED", Map.of(
                "characterId", character.getKey(),
                "messageId", turn.getPlayerMessage().getId().toString(),
                "turnId", turn.getId().toString(),
                "discoveredFacts", discoveredFacts
        ), now);
        ruleEngine.evaluate(session, DisclosurePolicy.messageEvent(
                character, turn.getPlayerMessage().getContent(), prepared.currentPresentedReferences()
        ), now);
        if (isExplicitConfession(session, character, modelResponse, reply) && !session.isSolved()) {
            session.markSolved(now);
            eventRecorder.record(session, "CASE_SOLVED", Map.of(
                    "resolution", "EXPLICIT_CONFESSION", "characterId", character.getKey()
            ), now);
        }
        boolean compacted = conversationMemoryService.compactIfNeeded(turn.getConversation());
        session.advanceContextRevision();
        turn.complete(
                characterMessage, compacted, generated.totalTokens(), generated.responseId(), now
        );
        attemptRepository.findByAttemptId(prepared.attemptId()).ifPresent(attempt -> {
            attempt.complete(generated.responseId(), providerMs, prepared.retrievalMs(), now);
            attemptRepository.save(attempt);
        });
        dialogueTurnRepository.save(turn);
        return toResponse(turn, playerId, false, demo, providerMs, prepared.retrievalMs());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(UUID turnId, UUID attemptId, String code, String message, UUID errorId) {
        dialogueTurnRepository.findByIdForUpdate(turnId).ifPresent(turn -> {
            if (turn.matchesAttempt(attemptId)) {
                failAttempt(turn, code, message, errorId, Instant.now());
                dialogueTurnRepository.save(turn);
            }
        });
    }

    @Transactional
    public DialogueTurnStatusResponse getStatus(UUID gameId, UUID clientTurnId, UUID playerId) {
        GameSession session = lockedSession(gameId, playerId);
        DialogueTurn turn = dialogueTurnRepository.findByGameSession_IdAndClientTurnId(gameId, clientTurnId)
                .orElseThrow(() -> new ResourceNotFoundException("Dialogue turn not found: " + clientTurnId));
        if (!turn.getGameSession().getId().equals(session.getId())) {
            throw new ResourceNotFoundException("Dialogue turn not found: " + clientTurnId);
        }
        if (turn.isExpired(Instant.now(), turnLease)) {
            failAttempt(
                    turn, "TURN_EXPIRED", "The processing attempt expired before completion.", null, Instant.now()
            );
            dialogueTurnRepository.save(turn);
        }
        List<DialogueTurnAttemptResponse> attempts = attemptRepository
                .findAllByDialogueTurn_IdOrderByAttemptNumberAsc(turn.getId()).stream()
                .map(this::toAttemptResponse)
                .toList();
        return new DialogueTurnStatusResponse(
                turn.getId(), turn.getClientTurnId(), turn.getStatus().name(), turn.getAttemptCount(),
                turn.getFailureCode(), turn.getFailureMessage(), turn.getFailureErrorId(), turn.getProcessingStartedAt(),
                turn.getCompletedAt(), turn.getFailedAt(), attempts
        );
    }

    private PreparedTurn prepareRetry(
            DialogueTurn turn, GameSession session, String playerText, Instant now
    ) {
        DetectiveCharacter character = turn.getCharacter();
        Conversation conversation = turn.getConversation();
        Message latest = messageRepository.findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .orElse(null);
        if (latest == null || !latest.getId().equals(turn.getPlayerMessage().getId())) {
            throw conflict("TURN_SUPERSEDED", turn,
                    "A newer message has superseded this failed dialogue turn.");
        }
        PreparedData data = prepareData(
                session, character, conversation, playerText, turn.getPresentedEvidenceKey()
        );
        PreparedData rendered = render(data, session, character, conversation);
        turn.getPlayerMessage().replaceInputContext(rendered.inputContext());
        messageRepository.save(turn.getPlayerMessage());
        turn.retry(session.getContextRevision(), rendered.retrievedEvidence(), UUID.randomUUID(), now);
        dialogueTurnRepository.save(turn);
        attemptRepository.save(new DialogueTurnAttempt(turn));
        return toPreparedTurn(turn, rendered, session.getId());
    }

    private void failAttempt(DialogueTurn turn, String code, String message, UUID errorId, Instant now) {
        String safeMessage = truncate(message, 2000);
        turn.fail(code, safeMessage, errorId, now);
        attemptRepository.findByAttemptId(turn.getCurrentAttemptId()).ifPresent(attempt -> {
            attempt.fail(code, safeMessage, errorId, now);
            attemptRepository.save(attempt);
        });
    }

    private DialogueTurnAttemptResponse toAttemptResponse(DialogueTurnAttempt attempt) {
        return new DialogueTurnAttemptResponse(
                attempt.getAttemptId(), attempt.getAttemptNumber(), attempt.getExpectedContextRevision(),
                attempt.getStatus().name(), attempt.getFailureCode(), attempt.getFailureMessage(),
                attempt.getFailureErrorId(), attempt.getProviderResponseId(), attempt.getProcessingStartedAt(),
                attempt.getCompletedAt(), attempt.getFailedAt()
        );
    }

    private PreparedData prepareData(
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation,
            String playerText,
            String evidenceKey
    ) {
        PresentedEvidenceService.PresentationContext presentation = presentedEvidenceService.prepare(
                session, conversation, evidenceKey
        );
        DisclosurePolicy.DisclosureDecision disclosure = disclosurePolicy.authorize(
                session, character, playerText, presentation.allPresentedReferences()
        );
        DialogueMode mode = DialogueMode.forCharacter(character);
        long retrievalStartedAt = System.nanoTime();
        List<String> retrievedEvidence = mode == DialogueMode.CASE_ASSISTANT
                ? evidenceRetrievalService.retrieve(session, playerText).stream()
                        .map(EvidenceRetrievalService.EvidenceMatch::evidenceKey).toList()
                : List.of();
        List<AuthorizedPromptContext.InterviewExcerpt> interviewExcerpts = mode == DialogueMode.CASE_ASSISTANT
                ? interviewRetrievalService.retrieve(session, conversation, playerText)
                : List.of();
        double retrievalMs = mode == DialogueMode.CASE_ASSISTANT
                ? elapsedMilliseconds(retrievalStartedAt)
                : 0;
        Map<String, Object> inputContext = new LinkedHashMap<>();
        if (presentation.currentEvidence() != null) {
            inputContext.put("presentedEvidenceKey", presentation.currentEvidence().getKey());
        }
        inputContext.put("retrievedEvidenceKeys", retrievedEvidence);
        inputContext.put("retrievedInterviewMessageIds", interviewExcerpts.stream()
                .map(item -> item.messageId().toString()).toList());
        inputContext.put("revealableFactKeys", disclosure.revealableFactKeys());
        inputContext.put("revealableEventKeys", disclosure.revealableEventKeys());
        return new PreparedData(
                presentation, disclosure, retrievedEvidence, interviewExcerpts, inputContext,
                retrievalMs, null, null, null
        );
    }

    private PreparedData render(
            PreparedData data,
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation
    ) {
        AuthorizedPromptContext context = promptContextAssembler.assemble(
                session, character, conversation, data.retrievedEvidence(), data.interviewExcerpts(),
                data.presentation(), data.disclosure()
        );
        PromptRenderer.RenderedPrompt prompt = promptRenderer.render(context);
        AuthorizedPromptContext budgetedContext = prompt.authorizedContext();
        List<String> includedRetrievedEvidence = budgetedContext instanceof AuthorizedPromptContext.CaseAssistantContext assistant
                ? assistant.retrievedEvidence().stream().map(AuthorizedPromptContext.EvidenceEntry::key).toList()
                : List.of();
        List<String> includedInterviewMessages = budgetedContext instanceof AuthorizedPromptContext.CaseAssistantContext assistant
                ? assistant.interviewExcerpts().stream().map(item -> item.messageId().toString()).toList()
                : List.of();
        Map<String, Object> renderedInputContext = new LinkedHashMap<>(data.inputContext());
        renderedInputContext.put("retrievedEvidenceKeys", includedRetrievedEvidence);
        renderedInputContext.put("retrievedInterviewMessageIds", includedInterviewMessages);
        return new PreparedData(
                data.presentation(), data.disclosure(), includedRetrievedEvidence, data.interviewExcerpts(),
                Map.copyOf(renderedInputContext), data.retrievalMs(), prompt, allowedFactKeys(budgetedContext),
                allowedSourceIds(budgetedContext)
        );
    }

    private PreparedTurn toPreparedTurn(DialogueTurn turn, PreparedData data, UUID gameId) {
        LlmRequest request = requestFactory.create(
                data.prompt(),
                turn.getGameSession().getStoryVersion().getId(),
                DialogueMode.forCharacter(turn.getCharacter()),
                turn.getCharacter().getKey(),
                turn.getGameSession().getPlayer().getId()
        );
        PromptDiagnostics diagnostics = data.prompt().diagnostics();
        LOGGER.info(
                "dialogue_prompt_compiled promptVersion={} mode={} turnId={} sections={} factKeys={} "
                        + "eventKeys={} sourceIds={} promptCharacters={}",
                request.promptVersion(), diagnostics.mode(), turn.getId(), diagnostics.sectionNames(),
                diagnostics.factKeys(), diagnostics.eventKeys(), diagnostics.sourceIds(),
                diagnostics.totalCharacters()
        );
        return new PreparedTurn(
                turn.getId(),
                turn.getCurrentAttemptId(),
                gameId,
                request,
                fallbackReply(turn.getCharacter()),
                data.allowedFactKeys(),
                data.allowedSourceIds(),
                data.disclosure().revealableFactKeys(),
                data.presentation().currentPresentedReferences(),
                data.retrievalMs()
        );
    }

    private void validateRetry(
            DialogueTurn turn, String characterKey, String playerText, String presentedEvidenceKey
    ) {
        boolean samePayload = turn.getCharacter().getKey().equals(characterKey)
                && turn.getPlayerMessage().getContent().equals(playerText)
                && Objects.equals(normalize(turn.getPresentedEvidenceKey()), presentedEvidenceKey);
        if (!samePayload) {
            throw conflict("IDEMPOTENCY_KEY_REUSED", turn,
                    "The client turn id was already used for a different message.");
        }
    }

    private ChatResponse toResponse(DialogueTurn turn, UUID playerId, boolean replayed) {
        Message response = turn.getCharacterMessage();
        if (response == null) {
            throw conflict("TURN_NOT_COMPLETED", turn, "This dialogue turn has no completed response.");
        }
        boolean demo = "local-demo".equals(response.getModel());
        return toResponse(turn, playerId, replayed, demo, 0, 0);
    }

    private ChatResponse toResponse(
            DialogueTurn turn,
            UUID playerId,
            boolean replayed,
            boolean demo,
            double providerMs,
            double retrievalMs
    ) {
        Message response = turn.getCharacterMessage();
        int promptTokens = response.getPromptTokens() == null ? 0 : response.getPromptTokens();
        int completionTokens = response.getCompletionTokens() == null ? 0 : response.getCompletionTokens();
        int totalTokens = turn.getTotalTokens() == null
                ? promptTokens + completionTokens
                : turn.getTotalTokens();
        int cacheHitTokens = Math.min(promptTokens, response.getCachedInputTokens());
        int cacheMissTokens = Math.max(0, promptTokens - cacheHitTokens);
        GameStateResponse state = gameSessionService.getGame(turn.getGameSession().getId(), playerId);
        return new ChatResponse(
                turn.getId(),
                turn.getClientTurnId(),
                replayed,
                response.getContent(),
                demo,
                state.caseSolved(),
                turn.shouldCompact(),
                new LlmUsageResponse(
                        promptTokens, completionTokens, totalTokens,
                        cacheHitTokens, cacheMissTokens, response.getCacheWriteTokens()
                ),
                Math.max(0, providerMs),
                Math.max(0, retrievalMs),
                turn.getRetrievedEvidenceKeys(),
                toConversation(turn.getConversation()),
                state
        );
    }

    private List<String> validateAndRecordFacts(
            GameSession session,
            DetectiveCharacter character,
            Set<String> revealableFactKeys,
            List<String> facts,
            Instant now
    ) {
        Map<String, CharacterFact> allowed = characterFactRepository.findAllByCharacter_Id(character.getId()).stream()
                .filter(item -> revealableFactKeys.contains(item.getFact().getKey()))
                .collect(java.util.stream.Collectors.toMap(item -> item.getFact().getKey(), item -> item));
        List<String> recorded = new ArrayList<>();
        facts.stream().distinct().forEach(key -> {
            CharacterFact link = allowed.get(key);
            if (link != null && !sessionFactRepository.existsByGameSession_IdAndFact_Id(
                    session.getId(), link.getFact().getId()
            )) {
                sessionFactRepository.save(new SessionFact(
                        session, link.getFact(), "CONVERSATION", character.getKey(), now
                ));
                eventRecorder.record(session, "FACT_DISCOVERED", Map.of(
                        "factId", key, "characterId", character.getKey()
                ), now);
                recorded.add(key);
            }
        });
        return List.copyOf(recorded);
    }

    boolean isExplicitConfession(
            GameSession session,
            DetectiveCharacter character,
            DialogueResponseContract.DialogueResponse response,
            String reply
    ) {
        Map<String, Object> solution = session.getStoryVersion().getSolution();
        if (!character.getKey().equals(String.valueOf(solution.getOrDefault("culpritRoleId", "")))) return false;
        if (!"CONFESS".equals(response.intent())) return false;
        Map<String, Object> condition = stringMap(solution.get("confessionCondition"));
        if (!conditionEvaluator.isSupported(condition)
                || !conditionEvaluator.matches(condition, stateFactory.load(session), GameEvent.command(
                        "PROCESS_MESSAGE", character.getKey(), reply
                ))) {
            return false;
        }
        List<String> verbs = stringList(solution.get("confessionVerbs"));
        List<String> victims = stringList(solution.get("victimAliases"));
        for (String sentence : reply.toLowerCase(Locale.ROOT).split("(?<=[.!?])\\s+|\\R+")) {
            if (!FIRST_PERSON.matcher(sentence).find() || DENIAL.matcher(sentence).find()) continue;
            boolean action = verbs.stream().map(value -> value.toLowerCase(Locale.ROOT)).anyMatch(sentence::contains);
            boolean victim = victims.stream().map(value -> value.toLowerCase(Locale.ROOT)).anyMatch(sentence::contains)
                    || sentence.matches(".*\\b(her|him|them)\\b.*");
            if (action && victim) return true;
        }
        return false;
    }

    Set<String> allowedFactKeys(AuthorizedPromptContext context) {
        return context.facts().stream()
                .filter(AuthorizedPromptContext.FactEntry::mayReveal)
                .map(AuthorizedPromptContext.FactEntry::key)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private Map<String, Object> stringMap(Object raw) {
        if (!(raw instanceof Map<?, ?> values)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        values.forEach((key, value) -> result.put(String.valueOf(key), value));
        return Map.copyOf(result);
    }

    private Set<String> allowedSourceIds(AuthorizedPromptContext context) {
        Set<String> result = new LinkedHashSet<>();
        context.presentedEvidence().forEach(item -> result.add(item.key()));
        context.previouslyPresentedEvidence().forEach(item -> result.add(item.key()));
        if (context instanceof AuthorizedPromptContext.CharacterContext character
                && character.priorStatement() != null) {
            result.add(character.priorStatement().key());
        }
        if (context instanceof AuthorizedPromptContext.CaseAssistantContext assistant) {
            assistant.retrievedEvidence().forEach(item -> result.add(item.key()));
            assistant.interviewExcerpts().forEach(item -> result.add(item.messageId().toString()));
        }
        return Set.copyOf(result);
    }

    private Conversation findOrCreateConversation(GameSession session, DetectiveCharacter character) {
        return conversationRepository.findByGameSession_IdAndCharacter_Id(session.getId(), character.getId())
                .orElseGet(() -> {
                    Conversation created = conversationRepository.save(new Conversation(session, character));
                    if (character.getOpeningMessage() != null && !character.getOpeningMessage().isBlank()) {
                        messageRepository.save(new Message(
                                created, "CHARACTER", character.getOpeningMessage(),
                                Map.of("opening", true), "story", 0, 0
                        ));
                    }
                    return created;
                });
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

    private DetectiveCharacter requireCharacter(GameSession session, String characterKey) {
        DetectiveCharacter character = characterRepository
                .findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), characterKey)
                .orElseThrow(() -> new InvalidGameCommandException(
                        "Character does not belong to this game: " + characterKey
                ));
        requireDialogueAvailable(character);
        return character;
    }

    private void requireDialogueAvailable(DetectiveCharacter character) {
        if (!character.isDialogueAvailable()) {
            throw new InvalidGameCommandException("Character is unavailable for dialogue: " + character.getKey());
        }
    }

    private DialogueTurnConflictException conflict(String code, DialogueTurn turn, String message) {
        return new DialogueTurnConflictException(code, turn.getId(), message);
    }

    private String fallbackReply(DetectiveCharacter character) {
        return character.getDemoReply() == null || character.getDemoReply().isBlank()
                ? "I don't know enough to answer that."
                : character.getDemoReply();
    }

    private String presentedEvidenceKey(Message message) {
        Object current = message.getInputContext().get("presentedEvidenceKey");
        if (current instanceof String value && !value.isBlank()) return value;
        List<String> legacy = stringList(message.getInputContext().get("presentedEvidenceKeys"));
        return legacy.isEmpty() ? null : legacy.getFirst();
    }

    private List<String> stringList(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        return values.stream().map(String::valueOf).toList();
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private double elapsedMilliseconds(long startedAt) {
        return Math.max(0, System.nanoTime() - startedAt) / 1_000_000.0;
    }

    private String truncate(String value, int limit) {
        if (value == null) return null;
        return value.length() <= limit ? value : value.substring(0, limit);
    }

    public record PrepareResult(PreparedTurn pending, ChatResponse replayedResponse) {
        public static PrepareResult pending(PreparedTurn turn) {
            return new PrepareResult(turn, null);
        }

        public static PrepareResult replayed(ChatResponse response) {
            return new PrepareResult(null, response);
        }

        public boolean isReplay() {
            return replayedResponse != null;
        }
    }

    public record PreparedTurn(
            UUID turnId,
            UUID attemptId,
            UUID gameId,
            LlmRequest request,
            String demoReply,
            Set<String> allowedFactKeys,
            Set<String> allowedSourceIds,
            Set<String> revealableFactKeys,
            Set<String> currentPresentedReferences,
            double retrievalMs
    ) {
        public PreparedTurn {
            allowedFactKeys = Set.copyOf(allowedFactKeys);
            allowedSourceIds = Set.copyOf(allowedSourceIds);
            revealableFactKeys = Set.copyOf(revealableFactKeys);
            currentPresentedReferences = Set.copyOf(currentPresentedReferences);
        }
    }

    private record PreparedData(
            PresentedEvidenceService.PresentationContext presentation,
            DisclosurePolicy.DisclosureDecision disclosure,
            List<String> retrievedEvidence,
            List<AuthorizedPromptContext.InterviewExcerpt> interviewExcerpts,
            Map<String, Object> inputContext,
            double retrievalMs,
            PromptRenderer.RenderedPrompt prompt,
            Set<String> allowedFactKeys,
            Set<String> allowedSourceIds
    ) {
    }
}
