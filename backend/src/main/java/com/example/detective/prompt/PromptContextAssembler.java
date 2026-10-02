package com.example.detective.prompt;

import com.example.detective.config.LlmProperties;
import com.example.detective.llm.LlmMessage;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.CharacterRelationship;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionEvent;
import com.example.detective.model.StoryEvent;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRelationshipRepository;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.MessageRepository;
import com.example.detective.repository.RelationshipEventLinkRepository;
import com.example.detective.repository.RelationshipFactLinkRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionFactRepository;
import com.example.detective.repository.StoryEventRepository;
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
    private final CharacterFactRepository characterFactRepository;
    private final CharacterRelationshipRepository relationshipRepository;
    private final RelationshipEventLinkRepository relationshipEventRepository;
    private final RelationshipFactLinkRepository relationshipFactRepository;
    private final FactRepository factRepository;
    private final StoryEventRepository timelineEventRepository;
    private final EventCharacterKnowledgeRepository eventKnowledgeRepository;
    private final SessionEventRepository sessionEventRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final int recentMessageLimit;

    public PromptContextAssembler(
            CharacterFactRepository characterFactRepository,
            CharacterRelationshipRepository relationshipRepository,
            RelationshipEventLinkRepository relationshipEventRepository,
            RelationshipFactLinkRepository relationshipFactRepository,
            FactRepository factRepository,
            StoryEventRepository timelineEventRepository,
            EventCharacterKnowledgeRepository eventKnowledgeRepository,
            SessionEventRepository sessionEventRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            LlmProperties properties
    ) {
        this.characterFactRepository = characterFactRepository;
        this.relationshipRepository = relationshipRepository;
        this.relationshipEventRepository = relationshipEventRepository;
        this.relationshipFactRepository = relationshipFactRepository;
        this.factRepository = factRepository;
        this.timelineEventRepository = timelineEventRepository;
        this.eventKnowledgeRepository = eventKnowledgeRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.recentMessageLimit = Math.max(1, properties.getRecentMessageLimit());
    }

    public AuthorizedPromptContext assemble(
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation,
            List<String> retrievedEvidenceKeys,
            List<AuthorizedPromptContext.InterviewExcerpt> interviewExcerpts,
            PresentedEvidenceService.PresentationContext presentation,
            DisclosurePolicy.DisclosureDecision disclosure
    ) {
        DialogueMode mode = DialogueMode.forCharacter(character);
        ConversationSummary summary = summaryRepository
                .findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .orElse(null);
        AuthorizedPromptContext.Persona persona = new AuthorizedPromptContext.Persona(
                character.getName(), character.getPromptMarkdown(), character.getPersonality(),
                character.getHiddenBackground(), character.getTimelineMarkdown()
        );
        List<AuthorizedPromptContext.FactEntry> facts = authorizedFacts(
                session, character, mode, disclosure.revealableFactKeys()
        );
        List<AuthorizedPromptContext.EventEntry> events = authorizedEvents(
                session, character, mode, disclosure.revealableEventKeys()
        );
        List<AuthorizedPromptContext.EvidenceEntry> currentEvidence = presentation.currentEvidence() == null
                ? List.of()
                : List.of(evidenceEntry(presentation.currentEvidence()));
        List<AuthorizedPromptContext.EvidenceEntry> previousEvidence = presentation
                .previouslyPresentedEvidence().stream().map(this::evidenceEntry).toList();
        ConversationMemory memory = summary == null
                ? ConversationMemory.empty()
                : ConversationMemory.fromMap(summary.getSummary());
        List<LlmMessage> recent = recentMessages(conversation, summary);
        AuthorizedPromptContext.WorldContext worldContext = new AuthorizedPromptContext.WorldContext(
                session.getStoryVersion().getSettingMarkdown(),
                session.getStoryVersion().getSocialNormsMarkdown(),
                session.getStoryVersion().getWorldRulesMarkdown()
        );
        if (mode == DialogueMode.CHARACTER) {
            return new AuthorizedPromptContext.CharacterContext(
                    session.getStoryVersion().getGameInstructionsMarkdown(),
                    worldContext, session.getStoryVersion().getInitialPublicFactsMarkdown(), persona, facts, events,
                    authorizedRelationships(session, character, facts, events),
                    evidenceEntry(character.getPriorStatementEvidence()), currentEvidence, previousEvidence,
                    memory, recent
            );
        }
        return new AuthorizedPromptContext.CaseAssistantContext(
                session.getStoryVersion().getGameInstructionsMarkdown(),
                worldContext, session.getStoryVersion().getInitialPublicFactsMarkdown(), persona, facts, events,
                currentEvidence, previousEvidence,
                authorizedEvidence(
                        session, retrievedEvidenceKeys,
                        presentation.allPresentedEvidence().stream().map(Evidence::getKey).collect(
                                java.util.stream.Collectors.toSet()
                        )
                ),
                interviewExcerpts,
                memory,
                recent
        );
    }

    private List<AuthorizedPromptContext.RelationshipEntry> authorizedRelationships(
            GameSession session, DetectiveCharacter character, List<AuthorizedPromptContext.FactEntry> facts,
            List<AuthorizedPromptContext.EventEntry> events
    ) {
        Map<String, AuthorizedPromptContext.FactEntry> revealableFacts = facts.stream()
                .filter(AuthorizedPromptContext.FactEntry::mayReveal)
                .collect(java.util.stream.Collectors.toMap(AuthorizedPromptContext.FactEntry::key,
                        java.util.function.Function.identity()));
        Map<String, AuthorizedPromptContext.EventEntry> authorizedEvents = events.stream()
                .filter(event -> !event.concealed())
                .collect(java.util.stream.Collectors.toMap(AuthorizedPromptContext.EventEntry::key,
                        java.util.function.Function.identity()));
        return relationshipRepository.findAllByStoryVersion_IdAndKnower_Id(
                session.getStoryVersion().getId(), character.getId()
        ).stream().filter(CharacterRelationship::isKnows)
                .sorted(Comparator.comparing(item -> item.getKnownCharacter().getName()))
                .map(item -> relationshipEntry(item, revealableFacts, authorizedEvents)).toList();
    }

    private AuthorizedPromptContext.RelationshipEntry relationshipEntry(
            CharacterRelationship relationship,
            Map<String, AuthorizedPromptContext.FactEntry> revealableFacts,
            Map<String, AuthorizedPromptContext.EventEntry> authorizedEvents
    ) {
        return new AuthorizedPromptContext.RelationshipEntry(
                relationship.getKnownCharacter().getName(), relationship.getRelationshipLabel(),
                relationship.getViewOfCharacter(),
                relationshipFactRepository.findAllByRelationship_Id(relationship.getId()).stream()
                        .map(link -> revealableFacts.get(link.getFact().getKey()))
                        .filter(java.util.Objects::nonNull).toList(),
                relationshipEventRepository.findAllByRelationship_Id(relationship.getId()).stream()
                        .filter(link -> authorizedEvents.containsKey(link.getEvent().getKey()))
                        .map(link -> new AuthorizedPromptContext.RelationshipEventEntry(
                                authorizedEvents.get(link.getEvent().getKey()).title(), link.getInterpretation()
                        )).toList()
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
        List<StoryEvent> events = new ArrayList<>(
                timelineEventRepository.findAllByStoryVersion_Id(session.getStoryVersion().getId())
        );
        events.sort(Comparator.comparingInt(StoryEvent::getSortOrder));

        List<AuthorizedPromptContext.EventEntry> result = new ArrayList<>();
        for (StoryEvent event : events) {
            EventCharacterKnowledge knowledge = personalKnowledge.get(event.getKey());
            boolean discovered = discoveredEventKeys.contains(event.getKey().toLowerCase(Locale.ROOT));
            if (!event.isPubliclyKnown() && knowledge == null && !discovered) continue;
            AuthorizedPromptContext.EventScope scope = event.isPubliclyKnown()
                    ? AuthorizedPromptContext.EventScope.PUBLIC
                    : knowledge != null
                    ? AuthorizedPromptContext.EventScope.PERSONAL
                    : AuthorizedPromptContext.EventScope.DISCOVERED;
            boolean concealed = knowledge != null && knowledge.isConcealed()
                    && !revealableEventKeys.contains(event.getKey());
            result.add(new AuthorizedPromptContext.EventEntry(
                    event.getKey(), eventDisplayTime(event), concealed ? "Concealed event" : event.getTitle(),
                    concealed ? "" : event.getDescription(), scope, concealed,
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

    private String eventDisplayTime(StoryEvent event) {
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
                evidence.getKey(), evidence.getTitle(), evidence.getDescription(),
                evidence.getContentMarkdown()
        );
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
        int firstMessage = covered == null
                ? Math.max(0, all.size() - recentMessageLimit)
                : start;
        return all.subList(firstMessage, all.size()).stream()
                .filter(message -> !"SYSTEM".equals(message.getRole()))
                .map(message -> new LlmMessage(
                        "PLAYER".equals(message.getRole()) ? "user" : "assistant",
                        message.getContent()
                ))
                .toList();
    }
}
