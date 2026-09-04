package com.example.detective.service;

import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ConversationMessageResponse;
import com.example.detective.dto.ConversationResponse;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.dto.LlmUsageResponse;
import com.example.detective.dto.ImportConversationsRequest;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.RuleEngine;
import com.example.detective.llm.LlmClient;
import com.example.detective.llm.LlmRequest;
import com.example.detective.llm.LlmResponse;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.prompt.DialogueMode;
import com.example.detective.prompt.DisclosurePolicy;
import com.example.detective.prompt.PromptContextAssembler;
import com.example.detective.prompt.PromptRenderer;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.MessageRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatService {
    private static final int COMPACTION_THRESHOLD = 16;
    private static final int MESSAGES_TO_KEEP = 8;
    private static final Pattern FIRST_PERSON = Pattern.compile("\\b(i|i'm|i did|i was|i killed|i murdered)\\b");
    private static final Pattern DENIAL = Pattern.compile("\\b(did not|didn't|never|would not|wouldn't)\\b");
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "by", "did", "do", "does", "for", "from",
            "how", "i", "in", "is", "it", "me", "of", "on", "or", "that", "the", "this", "to",
            "was", "what", "when", "where", "who", "why", "with", "you"
    );

    private final GameSessionRepository gameSessionRepository;
    private final CharacterRepository characterRepository;
    private final CharacterFactRepository characterFactRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final PresentedEvidenceService presentedEvidenceService;
    private final DisclosurePolicy disclosurePolicy;
    private final PromptContextAssembler promptContextAssembler;
    private final PromptRenderer promptRenderer;
    private final RuleEngine ruleEngine;
    private final GameEventRecorder eventRecorder;
    private final GameSessionService gameSessionService;
    private final LlmClient llmClient;
    private final int maxOutputTokens;

    public ChatService(
            GameSessionRepository gameSessionRepository,
            CharacterRepository characterRepository,
            CharacterFactRepository characterFactRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            PresentedEvidenceService presentedEvidenceService,
            DisclosurePolicy disclosurePolicy,
            PromptContextAssembler promptContextAssembler,
            PromptRenderer promptRenderer,
            RuleEngine ruleEngine,
            GameEventRecorder eventRecorder,
            GameSessionService gameSessionService,
            LlmClient llmClient,
            @Value("${app.llm.max-output-tokens:1200}") int maxOutputTokens
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.characterRepository = characterRepository;
        this.characterFactRepository = characterFactRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.presentedEvidenceService = presentedEvidenceService;
        this.disclosurePolicy = disclosurePolicy;
        this.promptContextAssembler = promptContextAssembler;
        this.promptRenderer = promptRenderer;
        this.ruleEngine = ruleEngine;
        this.eventRecorder = eventRecorder;
        this.gameSessionService = gameSessionService;
        this.llmClient = llmClient;
        this.maxOutputTokens = maxOutputTokens;
    }

    @Transactional
    public ChatResponse send(
            UUID gameId,
            String characterKey,
            String rawMessage,
            String presentedEvidenceKey,
            UUID playerId
    ) {
        GameSession session = lockedSession(gameId, playerId);
        if (!"ACTIVE".equals(session.getStatus())) {
            throw new InvalidGameCommandException("Only an active game can accept interview messages.");
        }
        DetectiveCharacter character = requireCharacter(session, characterKey);
        String playerText = rawMessage.trim();
        Conversation conversation = findOrCreateConversation(session, character);
        PresentedEvidenceService.PresentationContext presentation = presentedEvidenceService.prepare(
                session, conversation, presentedEvidenceKey
        );
        DisclosurePolicy.DisclosureDecision disclosure = disclosurePolicy.authorize(
                session, character, playerText, presentation.allPresentedReferences()
        );
        List<String> retrievedEvidence = retrieveEvidence(session, character, playerText);
        Map<String, Object> inputContext = new LinkedHashMap<>();
        if (presentation.currentEvidence() != null) {
            inputContext.put("presentedEvidenceKey", presentation.currentEvidence().getKey());
        }
        inputContext.put("retrievedEvidenceKeys", retrievedEvidence);
        inputContext.put("revealableFactKeys", disclosure.revealableFactKeys());
        inputContext.put("revealableEventKeys", disclosure.revealableEventKeys());
        Message playerMessage = messageRepository.save(new Message(
                conversation, "PLAYER", playerText, inputContext, Map.of(), null, null, null
        ));
        presentedEvidenceService.record(conversation, presentation.currentEvidence(), playerMessage);
        PromptRenderer.RenderedPrompt prompt = promptRenderer.render(
                promptContextAssembler.assemble(
                        session, character, conversation, retrievedEvidence, presentation, disclosure
                )
        );
        boolean demo = !llmClient.isAvailable();
        LlmResponse generated = demo ? demoResponse(character) : llmClient.generate(new LlmRequest(
                prompt.instructions(),
                prompt.messages(),
                maxOutputTokens,
                "detective_character_reply",
                responseSchema(),
                gameId.toString()
        ));
        Map<String, Object> structured = generated.structuredOutput();
        String reply = demo
                ? generated.text()
                : String.valueOf(structured.getOrDefault("reply", generated.text())).trim();
        if (reply.isBlank()) {
            reply = character.getDemoReply() == null || character.getDemoReply().isBlank()
                    ? "I don't know enough to answer that."
                    : character.getDemoReply();
        }
        List<String> discoveredFacts = validateAndRecordFacts(
                session, character, disclosure.revealableFactKeys(), structured.get("facts"), Instant.now()
        );
        Message characterMessage = messageRepository.save(new Message(
                conversation, "CHARACTER", reply, structured, generated.model(),
                generated.promptTokens(), generated.completionTokens()
        ));
        Instant now = Instant.now();
        eventRecorder.record(session, "MESSAGE_PROCESSED", Map.of(
                "characterId", character.getKey(), "messageId", playerMessage.getId().toString(),
                "discoveredFacts", discoveredFacts
        ), now);
        ruleEngine.evaluate(session, DisclosurePolicy.messageEvent(
                character, playerText, presentation.currentPresentedReferences()
        ), now);
        if (isExplicitConfession(session, character, reply) && !session.isSolved()) {
            session.markSolved(now);
            eventRecorder.record(session, "CASE_SOLVED", Map.of(
                    "resolution", "EXPLICIT_CONFESSION", "characterId", character.getKey()
            ), now);
        }
        boolean compacted = compactIfNeeded(conversation, characterMessage);
        GameStateResponse state = gameSessionService.getGame(gameId, playerId);
        return new ChatResponse(
                reply,
                demo,
                state.caseSolved(),
                compacted,
                new LlmUsageResponse(
                        generated.promptTokens(), generated.completionTokens(), generated.totalTokens(), 0,
                        generated.promptTokens()
                ),
                retrievedEvidence,
                toConversation(conversation),
                state
        );
    }

    @Transactional
    public ConversationResponse getConversation(UUID gameId, String characterKey, UUID playerId) {
        GameSession session = findSession(gameId, playerId);
        DetectiveCharacter character = requireCharacter(session, characterKey);
        return toConversation(findOrCreateConversation(session, character));
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> listConversations(UUID gameId, UUID playerId) {
        findSession(gameId, playerId);
        return conversationRepository.findAllByGameSession_IdOrderByStartedAtAsc(gameId).stream()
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
        if (request == null || request.conversations() == null) return List.of();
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
        return listConversations(gameId, playerId);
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

    private List<String> retrieveEvidence(GameSession session, DetectiveCharacter character, String query) {
        List<SessionEvidence> discovered = sessionEvidenceRepository
                .findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId());
        if (DialogueMode.forCharacter(character) != DialogueMode.CASE_ASSISTANT) {
            return List.of();
        }
        Set<String> terms = terms(query);
        boolean broad = query.toLowerCase(Locale.ROOT).matches(".*\\b(all|everything|entire|compare|timeline|alibis?|case summary)\\b.*");
        return discovered.stream()
                .map(item -> Map.entry(item.getEvidence(), evidenceScore(item.getEvidence(), terms, query)))
                .filter(item -> broad || item.getValue() > 0)
                .sorted(Map.Entry.<Evidence, Integer>comparingByValue().reversed()
                        .thenComparing(item -> item.getKey().getSortOrder()))
                .limit(broad ? 12 : 5)
                .map(item -> item.getKey().getKey())
                .toList();
    }

    private int evidenceScore(Evidence evidence, Set<String> terms, String query) {
        String title = nullToEmpty(evidence.getTitle()).toLowerCase(Locale.ROOT);
        String content = nullToEmpty(evidence.getContentMarkdown()).toLowerCase(Locale.ROOT);
        int score = terms.stream().mapToInt(term -> (title.contains(term) ? 10 : 0) + (content.contains(term) ? 2 : 0)).sum();
        if (query.toLowerCase(Locale.ROOT).contains(evidence.getKey().toLowerCase(Locale.ROOT))) score += 100;
        return score;
    }

    private Set<String> terms(String value) {
        Set<String> result = new LinkedHashSet<>();
        for (String term : value.toLowerCase(Locale.ROOT).split("[^a-z0-9'-]+")) {
            if (term.length() > 1 && !STOP_WORDS.contains(term)) result.add(term);
        }
        return result;
    }

    private List<String> validateAndRecordFacts(
            GameSession session,
            DetectiveCharacter character,
            Set<String> revealableFactKeys,
            Object rawFacts,
            Instant now
    ) {
        if (!(rawFacts instanceof List<?> values)) return List.of();
        Map<String, CharacterFact> allowed = characterFactRepository.findAllByCharacter_Id(character.getId()).stream()
                .filter(item -> revealableFactKeys.contains(item.getFact().getKey()))
                .collect(java.util.stream.Collectors.toMap(item -> item.getFact().getKey(), item -> item));
        List<String> recorded = new ArrayList<>();
        values.stream().map(String::valueOf).distinct().forEach(key -> {
            CharacterFact link = allowed.get(key);
            if (link != null && !sessionFactRepository.existsByGameSession_IdAndFact_Id(session.getId(), link.getFact().getId())) {
                sessionFactRepository.save(new SessionFact(session, link.getFact(), "CONVERSATION", character.getKey(), now));
                eventRecorder.record(session, "FACT_DISCOVERED", Map.of(
                        "factId", key, "characterId", character.getKey()
                ), now);
                recorded.add(key);
            }
        });
        return List.copyOf(recorded);
    }

    private boolean isExplicitConfession(GameSession session, DetectiveCharacter character, String reply) {
        Map<String, Object> solution = session.getStoryVersion().getSolution();
        if (!character.getKey().equals(String.valueOf(solution.getOrDefault("culpritRoleId", "")))) return false;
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

    private boolean compactIfNeeded(Conversation conversation, Message latest) {
        List<Message> all = messageRepository.findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId());
        if (all.size() < COMPACTION_THRESHOLD) return false;
        UUID covered = summaryRepository.findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .map(ConversationSummary::getCoveredThroughMessage).map(Message::getId).orElse(null);
        int coveredIndex = -1;
        for (int index = 0; index < all.size(); index++) {
            if (all.get(index).getId().equals(covered)) coveredIndex = index;
        }
        int throughIndex = all.size() - MESSAGES_TO_KEEP - 1;
        if (throughIndex <= coveredIndex) return false;
        List<Message> compacted = all.subList(0, throughIndex + 1);
        String digest = compacted.stream()
                .map(item -> item.getRole() + ": " + item.getContent())
                .reduce((left, right) -> left + "\n" + right).orElse("");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("kind", "conversation-memory");
        summary.put("dialogueDigest", digest.substring(Math.max(0, digest.length() - 12_000)));
        summary.put("coveredMessages", compacted.size());
        summary.put("note", "Player statements remain claims; character statements remain testimony.");
        summaryRepository.save(new ConversationSummary(
                conversation, compacted.getLast(), summary, Math.max(1, digest.length() / 4)
        ));
        return true;
    }

    private LlmResponse demoResponse(DetectiveCharacter character) {
        String reply = character.getDemoReply() == null || character.getDemoReply().isBlank()
                ? "I don't know enough to answer that."
                : character.getDemoReply();
        Map<String, Object> structured = Map.of("reply", reply, "facts", List.of());
        return new LlmResponse(reply, structured, "local-demo", 0, 0, 0);
    }

    private Map<String, Object> responseSchema() {
        return Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "reply", Map.of("type", "string"),
                        "facts", Map.of("type", "array", "items", Map.of("type", "string"))
                ),
                "required", List.of("reply", "facts")
        );
    }

    private ConversationResponse toConversation(Conversation conversation) {
        List<ConversationMessageResponse> messages = messageRepository
                .findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId()).stream()
                .map(item -> new ConversationMessageResponse(
                        item.getId(), item.getRole(), item.getContent(),
                        presentedEvidenceKey(item),
                        item.getStructuredResponse(), item.getModel(),
                        item.getPromptTokens(), item.getCompletionTokens(), item.getCreatedAt()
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
        return characterRepository.findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), characterKey)
                .orElseThrow(() -> new InvalidGameCommandException(
                        "Character does not belong to this game: " + characterKey
                ));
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

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

}
