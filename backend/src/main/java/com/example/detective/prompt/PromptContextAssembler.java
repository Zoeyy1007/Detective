package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionEvent;
import com.example.detective.model.TimelineEvent;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.MessageRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionFactRepository;
import com.example.detective.repository.TimelineEventRepository;
import com.example.detective.service.PresentedEvidenceService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PromptContextAssembler {
    private static final int RECENT_MESSAGE_LIMIT = 12;

    private final CharacterFactRepository characterFactRepository;
    private final FactRepository factRepository;
    private final TimelineEventRepository timelineEventRepository;
    private final EventCharacterKnowledgeRepository eventKnowledgeRepository;
    private final SessionEventRepository sessionEventRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;

    public PromptContextAssembler(
            CharacterFactRepository characterFactRepository,
            FactRepository factRepository,
            TimelineEventRepository timelineEventRepository,
            EventCharacterKnowledgeRepository eventKnowledgeRepository,
            SessionEventRepository sessionEventRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository
    ) {
        this.characterFactRepository = characterFactRepository;
        this.factRepository = factRepository;
        this.timelineEventRepository = timelineEventRepository;
        this.eventKnowledgeRepository = eventKnowledgeRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
    }

    public AuthorizedPromptContext assemble(
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation,
            List<String> retrievedEvidenceKeys,
            PresentedEvidenceService.PresentationContext presentation,
            DisclosurePolicy.DisclosureDecision disclosure
    ) {
        DialogueMode mode = DialogueMode.forCharacter(character);
        ConversationSummary summary = summaryRepository
                .findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .orElse(null);
        return new AuthorizedPromptContext(
                mode,
                session.getStoryVersion().getGameInstructionsMarkdown(),
                session.getStoryVersion().getPublicFactsMarkdown(),
                new AuthorizedPromptContext.Persona(
                        character.getName(), character.getPromptMarkdown(), character.getPersonality(),
                        character.getHiddenBackground(), character.getTimelineMarkdown()
                ),
                authorizedFacts(session, character, mode, disclosure.revealableFactKeys()),
                authorizedEvents(session, character, mode, disclosure.revealableEventKeys()),
                mode == DialogueMode.CHARACTER ? evidenceEntry(character.getPriorStatementEvidence()) : null,
                presentation.currentEvidence() == null
                        ? List.of()
                        : List.of(evidenceEntry(presentation.currentEvidence())),
                presentation.previouslyPresentedEvidence().stream().map(this::evidenceEntry).toList(),
                mode == DialogueMode.CASE_ASSISTANT
                        ? authorizedEvidence(
                                session, retrievedEvidenceKeys,
                                presentation.allPresentedEvidence().stream().map(Evidence::getKey).collect(
                                        java.util.stream.Collectors.toSet()
                                )
                        )
                        : List.of(),
                mode == DialogueMode.CASE_ASSISTANT
                        ? interviewExcerpts(session, conversation)
                        : List.of(),
                summary == null ? Map.of() : summary.getSummary(),
                recentMessages(conversation, summary)
        );
    }

    private List<AuthorizedPromptContext.FactEntry> authorizedFacts(
            GameSession session,
            DetectiveCharacter character,
            DialogueMode mode,
            Set<String> revealableFactKeys
    ) {
        Map<String, AuthorizedPromptContext.FactEntry> result = new LinkedHashMap<>();
        factRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(session.getStoryVersion().getId()).stream()
                .filter(fact -> !fact.isHidden())
                .forEach(fact -> result.put(fact.getKey(), factEntry(
                        fact, AuthorizedPromptContext.FactScope.PUBLIC, true,
                        fact.getRelatedCharacters().stream().anyMatch(item -> item.getId().equals(character.getId()))
                )));

        if (mode == DialogueMode.CHARACTER) {
            for (CharacterFact link : characterFactRepository.findAllByCharacter_Id(character.getId())) {
                result.put(link.getFact().getKey(), factEntry(
                        link.getFact(), AuthorizedPromptContext.FactScope.PERSONAL,
                        !link.getFact().isHidden() || revealableFactKeys.contains(link.getFact().getKey()), true
                ));
            }
        } else {
            sessionFactRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).forEach(link -> {
                Fact fact = link.getFact();
                result.putIfAbsent(fact.getKey(), factEntry(
                        fact, AuthorizedPromptContext.FactScope.DISCOVERED, true, false
                ));
            });
        }
        return List.copyOf(result.values());
    }

    private AuthorizedPromptContext.FactEntry factEntry(
            Fact fact,
            AuthorizedPromptContext.FactScope scope,
            boolean mayReveal,
            boolean directlyRelated
    ) {
        return new AuthorizedPromptContext.FactEntry(
                fact.getKey(), fact.getStatement(), fact.getDescription(), scope, mayReveal, directlyRelated
        );
    }

    private List<AuthorizedPromptContext.EventEntry> authorizedEvents(
            GameSession session,
            DetectiveCharacter character,
            DialogueMode mode,
            Set<String> revealableEventKeys
    ) {
        Map<String, EventCharacterKnowledge> personalKnowledge = new LinkedHashMap<>();
        if (mode == DialogueMode.CHARACTER) {
            eventKnowledgeRepository.findAllByCharacter_Id(character.getId())
                    .forEach(item -> personalKnowledge.put(item.getEvent().getKey(), item));
        }
        Set<String> discoveredEventKeys = mode == DialogueMode.CASE_ASSISTANT
                ? discoveredEventKeys(session)
                : Set.of();
        List<TimelineEvent> events = new ArrayList<>(
                timelineEventRepository.findAllByStoryVersion_Id(session.getStoryVersion().getId())
        );
        events.sort(Comparator.comparingInt(TimelineEvent::getSortOrder));

        List<AuthorizedPromptContext.EventEntry> result = new ArrayList<>();
        for (TimelineEvent event : events) {
            EventCharacterKnowledge knowledge = personalKnowledge.get(event.getKey());
            boolean discovered = discoveredEventKeys.contains(event.getKey().toLowerCase(Locale.ROOT));
            if (!event.isPubliclyKnown() && knowledge == null && !discovered) continue;
            AuthorizedPromptContext.EventScope scope = event.isPubliclyKnown()
                    ? AuthorizedPromptContext.EventScope.PUBLIC
                    : knowledge != null
                    ? AuthorizedPromptContext.EventScope.PERSONAL
                    : AuthorizedPromptContext.EventScope.DISCOVERED;
            result.add(new AuthorizedPromptContext.EventEntry(
                    event.getKey(), eventDisplayTime(event), event.getTitle(), event.getDescription(), scope,
                    knowledge != null && knowledge.isConcealed()
                            && !revealableEventKeys.contains(event.getKey()),
                    knowledge == null ? "" : knowledge.getCoverStory()
            ));
        }
        return List.copyOf(result);
    }

    private Set<String> discoveredEventKeys(GameSession session) {
        Set<String> keys = new LinkedHashSet<>();
        for (SessionEvent event : sessionEventRepository
                .findAllByGameSession_IdOrderByOccurredAtAsc(session.getId())) {
            keys.add(event.getType().toLowerCase(Locale.ROOT));
            Object eventId = event.getPayload().get("eventId");
            if (eventId != null) keys.add(String.valueOf(eventId).toLowerCase(Locale.ROOT));
        }
        return keys;
    }

    private String eventDisplayTime(TimelineEvent event) {
        if ("HISTORICAL".equals(event.getEventKind())) {
            return String.valueOf(event.getEventDate())
                    + (event.getEventTime() == null ? "" : " " + event.getEventTime());
        }
        return event.getDisplayTime();
    }

    private List<AuthorizedPromptContext.EvidenceEntry> authorizedEvidence(
            GameSession session, List<String> retrievedEvidenceKeys, Set<String> presentedEvidenceKeys
    ) {
        Map<String, Evidence> unlocked = new LinkedHashMap<>();
        sessionEvidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId())
                .forEach(item -> unlocked.put(item.getEvidence().getKey(), item.getEvidence()));
        return retrievedEvidenceKeys.stream()
                .distinct()
                .filter(key -> !presentedEvidenceKeys.contains(key))
                .map(unlocked::get)
                .filter(java.util.Objects::nonNull)
                .map(this::evidenceEntry)
                .toList();
    }

    private AuthorizedPromptContext.EvidenceEntry evidenceEntry(Evidence evidence) {
        return evidence == null ? null : new AuthorizedPromptContext.EvidenceEntry(
                evidence.getKey(), evidence.getTitle(), evidence.getDescription(), evidence.getContentMarkdown()
        );
    }

    private List<String> interviewExcerpts(GameSession session, Conversation activeConversation) {
        List<String> result = new ArrayList<>();
        for (Conversation conversation : conversationRepository
                .findAllByGameSession_IdOrderByStartedAtAsc(session.getId())) {
            if (conversation.getId().equals(activeConversation.getId())) continue;
            List<Message> messages = messageRepository
                    .findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId());
            int start = Math.max(0, messages.size() - 8);
            messages.subList(start, messages.size()).stream()
                    .filter(message -> !"SYSTEM".equals(message.getRole()))
                    .map(message -> conversation.getCharacter().getName() + " / "
                            + message.getRole() + ": " + message.getContent())
                    .forEach(result::add);
            if (result.size() >= 24) break;
        }
        return List.copyOf(result.subList(0, Math.min(result.size(), 24)));
    }

    private List<LlmMessage> recentMessages(Conversation conversation, ConversationSummary summary) {
        List<Message> all = messageRepository.findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId());
        UUID covered = summary == null || summary.getCoveredThroughMessage() == null
                ? null
                : summary.getCoveredThroughMessage().getId();
        int start = 0;
        if (covered != null) {
            for (int index = 0; index < all.size(); index++) {
                if (covered.equals(all.get(index).getId())) start = index + 1;
            }
        }
        return all.subList(Math.max(start, all.size() - RECENT_MESSAGE_LIMIT), all.size()).stream()
                .filter(message -> !"SYSTEM".equals(message.getRole()))
                .map(message -> new LlmMessage(
                        "PLAYER".equals(message.getRole()) ? "user" : "assistant",
                        message.getContent()
                ))
                .toList();
    }
}
