package com.example.detective.service;

import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ConversationMessageResponse;
import com.example.detective.dto.ConversationResponse;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.dto.LlmUsageResponse;
import com.example.detective.dto.ImportConversationsRequest;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEvent;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.RuleEngine;
import com.example.detective.llm.LlmClient;
import com.example.detective.llm.LlmMessage;
import com.example.detective.llm.LlmRequest;
import com.example.detective.llm.LlmResponse;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.model.TimelineEvent;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.MessageRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionFactRepository;
import com.example.detective.repository.TimelineEventRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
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
    private static final int RECENT_MESSAGE_LIMIT = 12;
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
    private final EvidenceRepository evidenceRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final FactRepository factRepository;
    private final TimelineEventRepository timelineEventRepository;
    private final EventCharacterKnowledgeRepository eventKnowledgeRepository;
    private final SessionEventRepository sessionEventRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final RuleEngine ruleEngine;
    private final GameEventRecorder eventRecorder;
    private final GameSessionService gameSessionService;
    private final LlmClient llmClient;
    private final int maxOutputTokens;

    public ChatService(
            GameSessionRepository gameSessionRepository,
            CharacterRepository characterRepository,
            CharacterFactRepository characterFactRepository,
            EvidenceRepository evidenceRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            FactRepository factRepository,
            TimelineEventRepository timelineEventRepository,
            EventCharacterKnowledgeRepository eventKnowledgeRepository,
            SessionEventRepository sessionEventRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            RuleEngine ruleEngine,
            GameEventRecorder eventRecorder,
            GameSessionService gameSessionService,
            LlmClient llmClient,
            @Value("${app.llm.max-output-tokens:1200}") int maxOutputTokens
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.characterRepository = characterRepository;
        this.characterFactRepository = characterFactRepository;
        this.evidenceRepository = evidenceRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.factRepository = factRepository;
        this.timelineEventRepository = timelineEventRepository;
        this.eventKnowledgeRepository = eventKnowledgeRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.ruleEngine = ruleEngine;
        this.eventRecorder = eventRecorder;
        this.gameSessionService = gameSessionService;
        this.llmClient = llmClient;
        this.maxOutputTokens = maxOutputTokens;
    }

    @Transactional
    public ChatResponse send(UUID gameId, String characterKey, String rawMessage, UUID playerId) {
        GameSession session = lockedSession(gameId, playerId);
        if (!"ACTIVE".equals(session.getStatus())) {
            throw new InvalidGameCommandException("Only an active game can accept interview messages.");
        }
        DetectiveCharacter character = requireCharacter(session, characterKey);
        String playerText = rawMessage.trim();
        Conversation conversation = findOrCreateConversation(session, character);
        Message playerMessage = messageRepository.save(new Message(
                conversation, "PLAYER", playerText, Map.of(), null, null, null
        ));

        List<String> retrievedEvidence = retrieveEvidence(session, character, playerText);
        PromptContext prompt = buildPrompt(session, character, conversation, retrievedEvidence);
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
        List<String> discoveredFacts = validateAndRecordFacts(session, character, structured.get("facts"), Instant.now());
        Message characterMessage = messageRepository.save(new Message(
                conversation, "CHARACTER", reply, structured, generated.model(),
                generated.promptTokens(), generated.completionTokens()
        ));
        Instant now = Instant.now();
        eventRecorder.record(session, "MESSAGE_PROCESSED", Map.of(
                "characterId", character.getKey(), "messageId", playerMessage.getId().toString(),
                "discoveredFacts", discoveredFacts
        ), now);
        ruleEngine.evaluate(session, GameEvent.command("PROCESS_MESSAGE", character.getKey(), playerText), now);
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

    private PromptContext buildPrompt(
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation,
            List<String> retrievedEvidenceKeys
    ) {
        List<CharacterFact> knowledge = characterFactRepository.findAllByCharacter_Id(character.getId());
        Map<String, String> allowedFactLines = new LinkedHashMap<>();
        factRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(session.getStoryVersion().getId()).stream()
                .filter(fact -> !fact.isHidden())
                .forEach(fact -> {
                    boolean directlyRelated = fact.getRelatedCharacters().stream()
                            .anyMatch(related -> related.getId().equals(character.getId()));
                    String description = fact.getDescription() == null || fact.getDescription().isBlank()
                            ? "" : " — " + fact.getDescription();
                    allowedFactLines.put(
                            fact.getKey(), "- [" + fact.getKey() + "] " + fact.getStatement() + description
                                    + (directlyRelated ? " (public knowledge; directly related to this persona)"
                                    : " (public knowledge)")
                    );
                });
        knowledge.forEach(link -> allowedFactLines.put(
                link.getFact().getKey(),
                "- [" + link.getFact().getKey() + "] " + link.getFact().getStatement()
                        + (link.isMayReveal() ? " (may reveal)" : " (do not reveal yet)")
        ));
        String allowedFacts = allowedFactLines.isEmpty() ? "No normalized character facts are defined."
                : String.join("\n", allowedFactLines.values());
        String allowedEvents = buildAllowedEventContext(session, character);
        Map<String, Evidence> evidenceByKey = evidenceRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(session.getStoryVersion().getId()).stream()
                .collect(java.util.stream.Collectors.toMap(Evidence::getKey, item -> item));
        String evidenceContext = retrievedEvidenceKeys.stream()
                .map(evidenceByKey::get)
                .filter(java.util.Objects::nonNull)
                .map(item -> "--- " + item.getTitle() + " [" + item.getKey() + "] ---\n"
                        + nullToEmpty(item.getContentMarkdown()))
                .reduce((left, right) -> left + "\n\n" + right)
                .orElse("No currently discovered evidence is relevant to this turn.");
        String personaEvidence = evidenceByKey.values().stream()
                .filter(item -> item.getRelatedCharacters().stream()
                        .anyMatch(related -> related.getId().equals(character.getId())))
                .map(item -> "--- " + item.getTitle() + " [" + item.getKey() + "] ---\n"
                        + nullToEmpty(item.getDescription()) + "\n" + nullToEmpty(item.getContentMarkdown()))
                .reduce((left, right) -> left + "\n\n" + right)
                .orElse("No evidence records are directly linked to this character.");
        String interviewContext = "case-assistant".equals(character.getKey())
                ? retrieveInterviewContext(session, conversation)
                : "";
        Map<String, Object> summary = summaryRepository
                .findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .map(ConversationSummary::getSummary)
                .orElse(Map.of());
        String instructions = String.join("\n\n",
                "## Character role\n" + nullToEmpty(character.getPromptMarkdown()),
                character.getPersonality() == null ? "" : "## Personality\n" + character.getPersonality(),
                character.getHiddenBackground() == null ? "" : "## Private background\n" + character.getHiddenBackground(),
                "## Character timeline\n" + nullToEmpty(character.getTimelineMarkdown()),
                "## Facts this character is allowed to know\n" + allowedFacts,
                "## Events this character is allowed to know\n" + allowedEvents,
                "## Evidence linked to this persona\n" + personaEvidence,
                summary.isEmpty() ? "" : "## Conversation summary\n" + summary,
                "## Retrieved, currently authorized evidence\n" + evidenceContext,
                interviewContext.isBlank() ? "" : "## Retrieved witness exchanges\n" + interviewContext,
                "Return a JSON object with a natural in-character reply and a facts array containing only fact keys explicitly admitted or revealed in this reply."
        );
        List<Message> messages = recentMessages(conversation);
        return new PromptContext(instructions, messages.stream().map(item -> new LlmMessage(
                "PLAYER".equals(item.getRole()) ? "user" : "assistant", item.getContent()
        )).toList());
    }

    private String retrieveInterviewContext(GameSession session, Conversation activeConversation) {
        return conversationRepository.findAllByGameSession_IdOrderByStartedAtAsc(session.getId()).stream()
                .filter(item -> !item.getId().equals(activeConversation.getId()))
                .flatMap(item -> messageRepository.findAllByConversation_IdOrderByCreatedAtAsc(item.getId()).stream()
                        .filter(message -> !"SYSTEM".equals(message.getRole()))
                        .skip(Math.max(0, messageRepository.countByConversation_Id(item.getId()) - 8))
                        .map(message -> item.getCharacter().getName() + " / " + message.getRole() + ": " + message.getContent()))
                .limit(24)
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");
    }

    private String buildAllowedEventContext(GameSession session, DetectiveCharacter character) {
        Map<UUID, EventCharacterKnowledge> personalKnowledge = eventKnowledgeRepository
                .findAllByCharacter_Id(character.getId()).stream()
                .collect(java.util.stream.Collectors.toMap(item -> item.getEvent().getId(), item -> item));
        Set<String> discoveredEventKeys = new HashSet<>();
        sessionEventRepository.findAllByGameSession_IdOrderByOccurredAtAsc(session.getId()).forEach(item -> {
            discoveredEventKeys.add(item.getType().toLowerCase(Locale.ROOT));
            Object eventId = item.getPayload().get("eventId");
            if (eventId != null) discoveredEventKeys.add(String.valueOf(eventId).toLowerCase(Locale.ROOT));
        });
        List<String> lines = new ArrayList<>();
        for (TimelineEvent event : timelineEventRepository.findAllByStoryVersion_Id(session.getStoryVersion().getId())) {
            EventCharacterKnowledge knowledge = personalKnowledge.get(event.getId());
            boolean discovered = discoveredEventKeys.contains(event.getKey().toLowerCase(Locale.ROOT));
            if (!event.isPubliclyKnown() && !discovered && knowledge == null) continue;
            String description = event.getDescription() == null || event.getDescription().isBlank()
                    ? "" : " — " + event.getDescription();
            String line = "- [" + event.getKey() + "] " + eventDisplayDate(event) + " "
                    + event.getTitle() + description;
            if (event.isPubliclyKnown()) line += " (publicly known)";
            if (discovered) line += " (discovered by the detective)";
            if (knowledge != null && knowledge.isConcealed() && !discovered) {
                line += "\n  PRIVATE INSTRUCTION: You know this is true but must conceal it."
                        + " Do not reveal the true event yet. Use this cover story when questioned: "
                        + knowledge.getCoverStory();
            } else if (knowledge != null) {
                line += " (personally known; may discuss truthfully)";
            }
            lines.add(line);
        }
        return lines.isEmpty() ? "No event records are currently available to this character."
                : String.join("\n", lines);
    }

    private String eventDisplayDate(TimelineEvent event) {
        if ("HISTORICAL".equals(event.getEventKind())) {
            return event.getEventDate() + (event.getEventTime() == null ? "" : " " + event.getEventTime());
        }
        return event.getDisplayTime() == null ? "" : event.getDisplayTime();
    }

    private List<Message> recentMessages(Conversation conversation) {
        List<Message> all = messageRepository.findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId());
        UUID covered = summaryRepository.findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .map(ConversationSummary::getCoveredThroughMessage)
                .map(Message::getId)
                .orElse(null);
        int start = 0;
        if (covered != null) {
            for (int index = 0; index < all.size(); index++) {
                if (covered.equals(all.get(index).getId())) start = index + 1;
            }
        }
        return all.subList(Math.max(start, all.size() - RECENT_MESSAGE_LIMIT), all.size());
    }

    private List<String> retrieveEvidence(GameSession session, DetectiveCharacter character, String query) {
        List<SessionEvidence> discovered = sessionEvidenceRepository
                .findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId());
        if (!"case-assistant".equals(character.getKey())) {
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
            GameSession session, DetectiveCharacter character, Object rawFacts, Instant now
    ) {
        if (!(rawFacts instanceof List<?> values)) return List.of();
        Map<String, CharacterFact> allowed = characterFactRepository.findAllByCharacter_Id(character.getId()).stream()
                .filter(CharacterFact::isMayReveal)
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
                        item.getId(), item.getRole(), item.getContent(), item.getStructuredResponse(), item.getModel(),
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

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record PromptContext(String instructions, List<LlmMessage> messages) {
    }
}
