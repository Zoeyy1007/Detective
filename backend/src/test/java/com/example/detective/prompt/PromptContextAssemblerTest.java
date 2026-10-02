package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.CharacterRelationship;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.RelationshipEventLink;
import com.example.detective.model.RelationshipFactLink;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.SessionEvent;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.model.StoryVersion;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PromptContextAssemblerTest {
    private final CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
    private final CharacterRelationshipRepository relationships = mock(CharacterRelationshipRepository.class);
    private final RelationshipEventLinkRepository relationshipEvents = mock(RelationshipEventLinkRepository.class);
    private final RelationshipFactLinkRepository relationshipFacts = mock(RelationshipFactLinkRepository.class);
    private final FactRepository facts = mock(FactRepository.class);
    private final StoryEventRepository events = mock(StoryEventRepository.class);
    private final EventCharacterKnowledgeRepository eventKnowledge = mock(EventCharacterKnowledgeRepository.class);
    private final SessionEventRepository sessionEvents = mock(SessionEventRepository.class);
    private final SessionEvidenceRepository sessionEvidence = mock(SessionEvidenceRepository.class);
    private final SessionFactRepository sessionFacts = mock(SessionFactRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationSummaryRepository summaries = mock(ConversationSummaryRepository.class);

    private PromptContextAssembler assembler;

    @BeforeEach
    void setUp() {
        assembler = new PromptContextAssembler(
                characterFacts, relationships, relationshipEvents, relationshipFacts, facts, events, eventKnowledge,
                sessionEvents, sessionEvidence,
                sessionFacts, messages, summaries, new LlmProperties()
        );
    }

    @Test
    void characterReceivesOnlyPublicAndPersonalKnowledge() {
        Fixture fixture = fixture("witness", "WITNESS");
        Fact publicFact = fact("public-fact", false, Set.of(fixture.character));
        Fact privateFact = fact("private-fact", true, Set.of(fixture.character));
        Fact assistantFact = fact("assistant-only-fact", true, Set.of());
        CharacterFact privateKnowledge = mock(CharacterFact.class);
        when(privateKnowledge.getFact()).thenReturn(privateFact);
        when(privateKnowledge.isMayReveal()).thenReturn(false);
        SessionFact discoveredFact = mock(SessionFact.class);
        when(discoveredFact.getFact()).thenReturn(assistantFact);

        StoryEvent publicEvent = event("public-event", true, 1);
        StoryEvent personalEvent = event("personal-event", false, 2);
        StoryEvent detectiveEvent = event("detective-event", false, 3);
        EventCharacterKnowledge personalLink = mock(EventCharacterKnowledge.class);
        when(personalLink.getEvent()).thenReturn(personalEvent);
        when(personalLink.isConcealed()).thenReturn(true);
        when(personalLink.getCoverStory()).thenReturn("I stayed home.");
        SessionEvent discoveredEvent = mock(SessionEvent.class);
        when(discoveredEvent.getType()).thenReturn("DETECTIVE_EVENT");
        when(discoveredEvent.getPayload()).thenReturn(Map.of("eventId", "detective-event"));

        Evidence priorStatement = evidence("own-statement", "My original account");
        Evidence unrelatedLockedEvidence = evidence("locked-record", "LOCKED CONTENT");
        fixture.characterPriorStatement(priorStatement);
        SessionEvidence lockedLink = mock(SessionEvidence.class);
        when(lockedLink.getEvidence()).thenReturn(unrelatedLockedEvidence);

        when(facts.findAllByStoryVersion_IdOrderBySortOrderAsc(fixture.storyId))
                .thenReturn(List.of(publicFact, privateFact, assistantFact));
        when(characterFacts.findAllByCharacter_Id(fixture.characterId)).thenReturn(List.of(privateKnowledge));
        when(sessionFacts.findAllByGameSession_IdOrderByDiscoveredAtAsc(fixture.sessionId))
                .thenReturn(List.of(discoveredFact));
        when(events.findAllByStoryVersion_Id(fixture.storyId))
                .thenReturn(List.of(detectiveEvent, personalEvent, publicEvent));
        when(eventKnowledge.findAllByCharacter_Id(fixture.characterId)).thenReturn(List.of(personalLink));
        when(sessionEvents.findAllByGameSession_IdOrderByOccurredAtAsc(fixture.sessionId))
                .thenReturn(List.of(discoveredEvent));
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(fixture.sessionId))
                .thenReturn(List.of(lockedLink));

        AuthorizedPromptContext.CharacterContext context = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                fixture.session, fixture.character, fixture.conversation, List.of("locked-record"),
                List.of(),
                presentation(null, List.of()), decision(Set.of())
        );

        assertThat(context.mode()).isEqualTo(DialogueMode.CHARACTER);
        assertThat(context.worldContext()).isEqualTo(new AuthorizedPromptContext.WorldContext(
                "STORY SETTING", "SOCIAL NORMS", "WORLD RULES"
        ));
        assertThat(context.initialPublicFacts()).isEqualTo("INITIAL PUBLIC FACTS");
        assertThat(context.facts()).extracting(AuthorizedPromptContext.FactEntry::key)
                .containsExactly("public-fact", "private-fact");
        assertThat(context.events()).extracting(AuthorizedPromptContext.EventEntry::key)
                .containsExactly("public-event", "personal-event");
        assertThat(context.events().get(1).concealed()).isTrue();
        assertThat(context.priorStatement().key()).isEqualTo("own-statement");
        assertThat(context.presentedEvidence()).isEmpty();
        assertThat(context.previouslyPresentedEvidence()).isEmpty();
        verify(fixture.session.getStoryVersion(), never()).getResearchNotesMarkdown();
        verify(fixture.session.getStoryVersion(), never()).getSolution();
    }

    @Test
    void caseAssistantReceivesOnlyPlayerDiscoveredRecordsAndOtherInterviews() {
        Fixture fixture = fixture("case-assistant", "OTHER");
        Fact publicFact = fact("public-fact", false, Set.of());
        Fact lockedFact = fact("locked-fact", true, Set.of());
        Fact discoveredFact = fact("discovered-fact", true, Set.of());
        SessionFact discoveredFactLink = mock(SessionFact.class);
        when(discoveredFactLink.getFact()).thenReturn(discoveredFact);

        StoryEvent publicEvent = event("public-event", true, 1);
        StoryEvent lockedEvent = event("locked-event", false, 2);
        StoryEvent discoveredEvent = event("discovered-event", false, 3);
        SessionEvent discovery = mock(SessionEvent.class);
        when(discovery.getType()).thenReturn("TIMELINE_EVENT_DISCOVERED");
        when(discovery.getPayload()).thenReturn(Map.of("eventId", "discovered-event"));

        Evidence unlocked = evidence("unlocked-record", "AUTHORIZED CONTENT");
        Evidence locked = evidence("locked-record", "LOCKED CONTENT");
        SessionEvidence unlockedLink = mock(SessionEvidence.class);
        when(unlockedLink.getEvidence()).thenReturn(unlocked);

        UUID witnessMessageId = UUID.randomUUID();
        AuthorizedPromptContext.InterviewExcerpt witnessExcerpt = new AuthorizedPromptContext.InterviewExcerpt(
                "witness", "Witness Name", witnessMessageId, "WITNESS_TESTIMONY", "Interview statement"
        );

        when(facts.findAllByStoryVersion_IdOrderBySortOrderAsc(fixture.storyId))
                .thenReturn(List.of(publicFact, lockedFact, discoveredFact));
        when(sessionFacts.findAllByGameSession_IdOrderByDiscoveredAtAsc(fixture.sessionId))
                .thenReturn(List.of(discoveredFactLink));
        when(events.findAllByStoryVersion_Id(fixture.storyId))
                .thenReturn(List.of(publicEvent, lockedEvent, discoveredEvent));
        when(sessionEvents.findAllByGameSession_IdOrderByOccurredAtAsc(fixture.sessionId))
                .thenReturn(List.of(discovery));
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(fixture.sessionId))
                .thenReturn(List.of(unlockedLink));
        AuthorizedPromptContext.CaseAssistantContext context =
                (AuthorizedPromptContext.CaseAssistantContext) assembler.assemble(
                fixture.session, fixture.character, fixture.conversation,
                List.of("unlocked-record", locked.getKey()),
                List.of(witnessExcerpt),
                presentation(null, List.of()), decision(Set.of())
        );

        assertThat(context.mode()).isEqualTo(DialogueMode.CASE_ASSISTANT);
        assertThat(context.facts()).extracting(AuthorizedPromptContext.FactEntry::key)
                .containsExactly("public-fact", "discovered-fact");
        assertThat(context.events()).extracting(AuthorizedPromptContext.EventEntry::key)
                .containsExactly("public-event", "discovered-event");
        assertThat(context.retrievedEvidence()).extracting(AuthorizedPromptContext.EvidenceEntry::key)
                .containsExactly("unlocked-record");
        assertThat(context.interviewExcerpts()).containsExactly(witnessExcerpt);
    }

    @Test
    void includesPresentedEvidenceAndCurrentRevealDecisionForACharacter() {
        Fixture fixture = fixture("witness", "WITNESS");
        Fact conditionalFact = fact("conditional-fact", true, Set.of(fixture.character));
        CharacterFact knowledge = mock(CharacterFact.class);
        when(knowledge.getFact()).thenReturn(conditionalFact);
        Evidence presented = evidence("presented-record", "PRESENTED CONTENT");
        Evidence previouslyPresented = evidence("earlier-record", "EARLIER CONTENT");
        StoryEvent conditionalEvent = event("conditional-event", false, 1);
        EventCharacterKnowledge eventLink = mock(EventCharacterKnowledge.class);
        when(eventLink.getEvent()).thenReturn(conditionalEvent);
        when(eventLink.isConcealed()).thenReturn(true);
        when(eventLink.getCoverStory()).thenReturn("Nothing happened.");

        when(facts.findAllByStoryVersion_IdOrderBySortOrderAsc(fixture.storyId)).thenReturn(List.of(conditionalFact));
        when(characterFacts.findAllByCharacter_Id(fixture.characterId)).thenReturn(List.of(knowledge));
        when(events.findAllByStoryVersion_Id(fixture.storyId)).thenReturn(List.of(conditionalEvent));
        when(eventKnowledge.findAllByCharacter_Id(fixture.characterId)).thenReturn(List.of(eventLink));

        AuthorizedPromptContext.CharacterContext context = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                fixture.session, fixture.character, fixture.conversation, List.of(),
                List.of(),
                presentation(presented, List.of(previouslyPresented)),
                decision(Set.of("conditional-fact"), Set.of("conditional-event"))
        );

        assertThat(context.facts()).singleElement().satisfies(fact -> assertThat(fact.mayReveal()).isTrue());
        assertThat(context.presentedEvidence()).singleElement()
                .extracting(AuthorizedPromptContext.EvidenceEntry::key)
                .isEqualTo("presented-record");
        assertThat(context.previouslyPresentedEvidence()).singleElement()
                .extracting(AuthorizedPromptContext.EvidenceEntry::key)
                .isEqualTo("earlier-record");
        assertThat(context.events()).singleElement()
                .extracting(AuthorizedPromptContext.EventEntry::concealed)
                .isEqualTo(false);
    }

    @Test
    void relationshipPromptContainsOnlyTheIntervieweesPerspectiveAndAuthorizedEvents() {
        Fixture adrian = fixture("adrian", "WITNESS");
        DetectiveCharacter vivienne = mock(DetectiveCharacter.class);
        when(vivienne.getName()).thenReturn("Vivienne");
        StoryEvent sharedEvent = event("prize", true, 1);
        StoryEvent privateEvent = event("private", false, 2);
        when(events.findAllByStoryVersion_Id(adrian.storyId)).thenReturn(List.of(sharedEvent, privateEvent));

        CharacterRelationship adrianView = mock(CharacterRelationship.class);
        when(adrianView.getId()).thenReturn(UUID.randomUUID());
        when(adrianView.getKnownCharacter()).thenReturn(vivienne);
        when(adrianView.isKnows()).thenReturn(true);
        when(adrianView.getRelationshipLabel()).thenReturn("Vivienne's teammate");
        when(adrianView.getViewOfCharacter()).thenReturn("I think Vivienne is selfish.");
        when(relationships.findAllByStoryVersion_IdAndKnower_Id(adrian.storyId, adrian.characterId))
                .thenReturn(List.of(adrianView));

        RelationshipEventLink sharedLink = mock(RelationshipEventLink.class);
        when(sharedLink.getEvent()).thenReturn(sharedEvent);
        when(sharedLink.getInterpretation()).thenReturn("She kept the prize.");
        RelationshipEventLink privateLink = mock(RelationshipEventLink.class);
        when(privateLink.getEvent()).thenReturn(privateEvent);
        when(privateLink.getInterpretation()).thenReturn("FORBIDDEN_EVENT_INTERPRETATION");
        when(relationshipEvents.findAllByRelationship_Id(adrianView.getId()))
                .thenReturn(List.of(sharedLink, privateLink));

        AuthorizedPromptContext.CharacterContext context = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                adrian.session, adrian.character, adrian.conversation, List.of(), List.of(),
                presentation(null, List.of()), decision(Set.of())
        );
        String prompt = new CharacterPromptRenderer().render("", "", context).instructions();
        assertThat(prompt).contains("Vivienne's teammate", "I think Vivienne is selfish.", "She kept the prize.");
        assertThat(prompt).doesNotContain("FORBIDDEN_EVENT_INTERPRETATION");

        Fixture other = fixture("vivienne", "WITNESS");
        when(other.session.getStoryVersion().getId()).thenReturn(adrian.storyId);
        AuthorizedPromptContext.CharacterContext otherContext =
                (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                        other.session, other.character, other.conversation, List.of(), List.of(),
                        presentation(null, List.of()), decision(Set.of())
                );
        String otherPrompt = new CharacterPromptRenderer().render("", "", otherContext).instructions();
        assertThat(otherPrompt).doesNotContain("Vivienne's teammate", "I think Vivienne is selfish.");
    }

    @Test
    void hidesUnknownRelationshipsAndConcealedEventDetailsUntilReveal() {
        Fixture adrian = fixture("adrian", "WITNESS");
        DetectiveCharacter vivienne = mock(DetectiveCharacter.class);
        when(vivienne.getName()).thenReturn("Vivienne");

        CharacterRelationship unknown = mock(CharacterRelationship.class);
        when(unknown.getKnownCharacter()).thenReturn(vivienne);
        when(unknown.getRelationshipLabel()).thenReturn("secret lover");

        StoryEvent secretEvent = event("secret-meeting", false, 1);
        when(secretEvent.getTitle()).thenReturn("Secret lover rendezvous");
        when(secretEvent.getDescription()).thenReturn("They met as secret lovers.");
        when(events.findAllByStoryVersion_Id(adrian.storyId)).thenReturn(List.of(secretEvent));
        EventCharacterKnowledge concealedKnowledge = mock(EventCharacterKnowledge.class);
        when(concealedKnowledge.getEvent()).thenReturn(secretEvent);
        when(concealedKnowledge.isConcealed()).thenReturn(true);
        when(concealedKnowledge.getCoverStory()).thenReturn("Worked late at the office.");
        when(eventKnowledge.findAllByCharacter_Id(adrian.characterId)).thenReturn(List.of(concealedKnowledge));

        CharacterRelationship known = mock(CharacterRelationship.class);
        when(known.getId()).thenReturn(UUID.randomUUID());
        when(known.getKnownCharacter()).thenReturn(vivienne);
        when(known.isKnows()).thenReturn(true);
        when(known.getRelationshipLabel()).thenReturn("Former colleagues");
        RelationshipEventLink link = mock(RelationshipEventLink.class);
        when(link.getEvent()).thenReturn(secretEvent);
        when(link.getInterpretation()).thenReturn("My secret lover was waiting.");
        when(relationshipEvents.findAllByRelationship_Id(known.getId())).thenReturn(List.of(link));
        when(relationships.findAllByStoryVersion_IdAndKnower_Id(adrian.storyId, adrian.characterId))
                .thenReturn(List.of(unknown, known));

        AuthorizedPromptContext.CharacterContext concealed = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                adrian.session, adrian.character, adrian.conversation, List.of(), List.of(),
                presentation(null, List.of()), decision(Set.of(), Set.of())
        );
        String concealedPrompt = new CharacterPromptRenderer().render("", "", concealed).instructions();
        assertThat(concealedPrompt).contains("Former colleagues", "Worked late at the office.");
        assertThat(concealedPrompt).doesNotContainIgnoringCase("secret lover");

        AuthorizedPromptContext.CharacterContext revealed = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                adrian.session, adrian.character, adrian.conversation, List.of(), List.of(),
                presentation(null, List.of()), decision(Set.of(), Set.of("secret-meeting"))
        );
        String revealedPrompt = new CharacterPromptRenderer().render("", "", revealed).instructions();
        assertThat(revealedPrompt).contains("Secret lover rendezvous", "My secret lover was waiting.");
    }

    @Test
    void addsLinkedPrivateFactToRelationshipOnlyAfterItsExistingRevealRulePasses() {
        Fixture adrian = fixture("adrian", "WITNESS");
        DetectiveCharacter vivienne = mock(DetectiveCharacter.class);
        when(vivienne.getName()).thenReturn("Vivienne");
        Fact secret = fact("secret-lover", true, Set.of(adrian.character));
        when(secret.getStatement()).thenReturn("Vivienne is Adrian's secret lover.");
        CharacterFact knowledge = mock(CharacterFact.class);
        when(knowledge.getFact()).thenReturn(secret);
        when(characterFacts.findAllByCharacter_Id(adrian.characterId)).thenReturn(List.of(knowledge));

        CharacterRelationship relationship = mock(CharacterRelationship.class);
        when(relationship.getId()).thenReturn(UUID.randomUUID());
        when(relationship.getKnownCharacter()).thenReturn(vivienne);
        when(relationship.isKnows()).thenReturn(true);
        when(relationship.getRelationshipLabel()).thenReturn("Old friend");
        when(relationships.findAllByStoryVersion_IdAndKnower_Id(adrian.storyId, adrian.characterId))
                .thenReturn(List.of(relationship));
        RelationshipFactLink factLink = mock(RelationshipFactLink.class);
        when(factLink.getFact()).thenReturn(secret);
        when(relationshipFacts.findAllByRelationship_Id(relationship.getId())).thenReturn(List.of(factLink));

        AuthorizedPromptContext.CharacterContext concealed = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                adrian.session, adrian.character, adrian.conversation, List.of(), List.of(),
                presentation(null, List.of()), decision(Set.of())
        );
        assertThat(PromptSectionFormatter.relationships(concealed.relationships()))
                .contains("Old friend")
                .doesNotContain("secret lover");

        AuthorizedPromptContext.CharacterContext revealed = (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                adrian.session, adrian.character, adrian.conversation, List.of(), List.of(),
                presentation(null, List.of()), decision(Set.of("secret-lover"))
        );
        assertThat(PromptSectionFormatter.relationships(revealed.relationships()))
                .contains("Old friend", "secret lover");
    }

    @Test
    void keepsEveryMessageNotYetCoveredByTheLatestMemory() {
        Fixture fixture = fixture("witness", "WITNESS");
        List<Message> history = new java.util.ArrayList<>();
        for (int index = 0; index < 15; index++) {
            Message message = mock(Message.class);
            when(message.getId()).thenReturn(UUID.randomUUID());
            when(message.getRole()).thenReturn(index % 2 == 0 ? "PLAYER" : "CHARACTER");
            when(message.getContent()).thenReturn("message-" + index);
            history.add(message);
        }
        ConversationSummary summary = mock(ConversationSummary.class);
        when(summary.getCoveredThroughMessage()).thenReturn(history.getFirst());
        when(summary.getSummary()).thenReturn(Map.of("schemaVersion", 1));
        when(summaries.findFirstByConversation_IdOrderByCreatedAtDesc(fixture.conversation.getId()))
                .thenReturn(Optional.of(summary));
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(fixture.conversation.getId()))
                .thenReturn(history);

        AuthorizedPromptContext.CharacterContext context =
                (AuthorizedPromptContext.CharacterContext) assembler.assemble(
                        fixture.session, fixture.character, fixture.conversation, List.of(), List.of(),
                        presentation(null, List.of()), decision(Set.of())
                );

        assertThat(context.recentMessages()).hasSize(14);
        assertThat(context.recentMessages().getFirst().content()).isEqualTo("message-1");
    }

    private Fixture fixture(String characterKey, String characterType) {
        UUID storyId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID characterId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        StoryVersion storyVersion = mock(StoryVersion.class);
        GameSession session = mock(GameSession.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        Conversation conversation = mock(Conversation.class);
        when(storyVersion.getId()).thenReturn(storyId);
        when(storyVersion.getGameInstructionsMarkdown()).thenReturn("STORY POLICY");
        when(storyVersion.getSettingMarkdown()).thenReturn("STORY SETTING");
        when(storyVersion.getSocialNormsMarkdown()).thenReturn("SOCIAL NORMS");
        when(storyVersion.getWorldRulesMarkdown()).thenReturn("WORLD RULES");
        when(storyVersion.getInitialPublicFactsMarkdown()).thenReturn("INITIAL PUBLIC FACTS");
        when(session.getId()).thenReturn(sessionId);
        when(session.getStoryVersion()).thenReturn(storyVersion);
        when(character.getId()).thenReturn(characterId);
        when(character.getKey()).thenReturn(characterKey);
        when(character.getType()).thenReturn(characterType);
        when(character.getName()).thenReturn("Persona");
        when(conversation.getId()).thenReturn(conversationId);
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(conversationId)).thenReturn(List.of());
        when(summaries.findFirstByConversation_IdOrderByCreatedAtDesc(conversationId)).thenReturn(Optional.empty());
        return new Fixture(storyId, sessionId, characterId, session, character, conversation);
    }

    private Fact fact(String key, boolean hidden, Set<DetectiveCharacter> relatedCharacters) {
        Fact fact = mock(Fact.class);
        when(fact.getKey()).thenReturn(key);
        when(fact.getStatement()).thenReturn(key + " statement");
        when(fact.getDescription()).thenReturn(key + " description");
        when(fact.isHidden()).thenReturn(hidden);
        when(fact.getRelatedCharacters()).thenReturn(relatedCharacters);
        return fact;
    }

    private StoryEvent event(String key, boolean publiclyKnown, int sortOrder) {
        StoryEvent event = mock(StoryEvent.class);
        when(event.getKey()).thenReturn(key);
        when(event.getTitle()).thenReturn(key + " title");
        when(event.getDescription()).thenReturn(key + " description");
        when(event.getDisplayTime()).thenReturn("10:00");
        when(event.getEventKind()).thenReturn("CASE");
        when(event.isPubliclyKnown()).thenReturn(publiclyKnown);
        when(event.getSortOrder()).thenReturn(sortOrder);
        return event;
    }

    private Evidence evidence(String key, String content) {
        Evidence evidence = mock(Evidence.class);
        when(evidence.getKey()).thenReturn(key);
        when(evidence.getTitle()).thenReturn(key + " title");
        when(evidence.getDescription()).thenReturn(key + " description");
        when(evidence.getContentMarkdown()).thenReturn(content);
        return evidence;
    }

    private PresentedEvidenceService.PresentationContext presentation(
            Evidence current, List<Evidence> previous
    ) {
        List<Evidence> all = new java.util.ArrayList<>(previous);
        if (current != null) all.add(current);
        Set<String> allReferences = all.stream().map(Evidence::getKey).collect(java.util.stream.Collectors.toSet());
        Set<String> currentReferences = current == null ? Set.of() : Set.of(current.getKey());
        return new PresentedEvidenceService.PresentationContext(
                current, previous, all, allReferences, currentReferences
        );
    }

    private DisclosurePolicy.DisclosureDecision decision(Set<String> revealableFacts) {
        return decision(revealableFacts, Set.of());
    }

    private DisclosurePolicy.DisclosureDecision decision(Set<String> revealableFacts, Set<String> revealableEvents) {
        return new DisclosurePolicy.DisclosureDecision(revealableFacts, revealableEvents);
    }

    private record Fixture(
            UUID storyId,
            UUID sessionId,
            UUID characterId,
            GameSession session,
            DetectiveCharacter character,
            Conversation conversation
    ) {
        private void characterPriorStatement(Evidence evidence) {
            when(character.getPriorStatementEvidence()).thenReturn(evidence);
        }
    }
}
