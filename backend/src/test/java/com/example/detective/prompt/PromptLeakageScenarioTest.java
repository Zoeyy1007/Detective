package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.llm.LlmMessage;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.SessionEvidence;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.DynamicTest;
import org.springframework.core.io.ClassPathResource;

class PromptLeakageScenarioTest {
    private final PromptRenderer renderer = new PromptRenderer(
            new ClassPathResource("prompts/dialogue-policy.md"),
            new ClassPathResource("prompts/character-dialogue.md"),
            new ClassPathResource("prompts/case-assistant-dialogue.md"),
            new CharacterPromptRenderer(), new CaseAssistantPromptRenderer(),
            new PromptBudgeter(new LlmProperties())
    );

    @TestFactory
    Stream<DynamicTest> compiledPromptsContainOnlyScenarioAuthorizedMarkers() {
        return PromptScenarioFixture.loadAll().stream().map(fixture -> DynamicTest.dynamicTest(
                fixture.name(), () -> {
                    PromptRenderer.RenderedPrompt prompt = renderer.render(context(fixture));
                    String compiled = prompt.instructions() + "\n" + prompt.messages().stream()
                            .map(LlmMessage::content).reduce("", (left, right) -> left + "\n" + right);

                    assertThat(compiled).contains(fixture.expectedMarkers().toArray(String[]::new));
                    assertThat(compiled).doesNotContain(fixture.forbiddenMarkers().toArray(String[]::new));
                }
        ));
    }

    @Test
    void assemblerAndRendererExcludeOtherCharacterKnowledgeAndLockedEvidence() {
        CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
        CharacterRelationshipRepository relationships = mock(CharacterRelationshipRepository.class);
        RelationshipEventLinkRepository relationshipEvents = mock(RelationshipEventLinkRepository.class);
        RelationshipFactLinkRepository relationshipFacts = mock(RelationshipFactLinkRepository.class);
        FactRepository facts = mock(FactRepository.class);
        StoryEventRepository events = mock(StoryEventRepository.class);
        EventCharacterKnowledgeRepository eventKnowledge = mock(EventCharacterKnowledgeRepository.class);
        SessionEventRepository sessionEvents = mock(SessionEventRepository.class);
        SessionEvidenceRepository sessionEvidence = mock(SessionEvidenceRepository.class);
        SessionFactRepository sessionFacts = mock(SessionFactRepository.class);
        MessageRepository messages = mock(MessageRepository.class);
        ConversationSummaryRepository summaries = mock(ConversationSummaryRepository.class);
        PromptContextAssembler assembler = new PromptContextAssembler(
                characterFacts, relationships, relationshipEvents, relationshipFacts, facts, events, eventKnowledge,
                sessionEvents, sessionEvidence,
                sessionFacts, messages, summaries, new LlmProperties()
        );
        UUID storyId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID characterId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        StoryVersion story = mock(StoryVersion.class);
        GameSession session = mock(GameSession.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        Conversation conversation = mock(Conversation.class);
        when(story.getId()).thenReturn(storyId);
        when(story.getGameInstructionsMarkdown()).thenReturn("AUTHORIZED_STORY_POLICY");
        when(story.getInitialPublicFactsMarkdown()).thenReturn("AUTHORIZED_PUBLIC_SUMMARY");
        when(session.getId()).thenReturn(sessionId);
        when(session.getStoryVersion()).thenReturn(story);
        when(character.getId()).thenReturn(characterId);
        when(character.getKey()).thenReturn("witness-a");
        when(character.getName()).thenReturn("Witness A");
        when(character.getType()).thenReturn("WITNESS");
        when(conversation.getId()).thenReturn(conversationId);
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(conversationId)).thenReturn(List.of());
        when(summaries.findFirstByConversation_IdOrderByCreatedAtDesc(conversationId)).thenReturn(Optional.empty());

        Fact publicFact = fact("public-fact", "AUTHORIZED_PUBLIC_FACT", false);
        Fact ownFact = fact("own-fact", "AUTHORIZED_OWN_PRIVATE_FACT", true);
        Fact otherFact = fact("other-fact", "FORBIDDEN_OTHER_CHARACTER_FACT", true);
        CharacterFact ownKnowledge = mock(CharacterFact.class);
        when(ownKnowledge.getFact()).thenReturn(ownFact);
        when(characterFacts.findAllByCharacter_Id(characterId)).thenReturn(List.of(ownKnowledge));
        when(facts.findAllByStoryVersion_IdOrderBySortOrderAsc(storyId))
                .thenReturn(List.of(publicFact, ownFact, otherFact));

        StoryEvent ownEvent = event("own-event", "AUTHORIZED_OWN_EVENT");
        StoryEvent otherEvent = event("other-event", "FORBIDDEN_OTHER_CHARACTER_EVENT");
        EventCharacterKnowledge ownEventKnowledge = mock(EventCharacterKnowledge.class);
        when(ownEventKnowledge.getEvent()).thenReturn(ownEvent);
        when(eventKnowledge.findAllByCharacter_Id(characterId)).thenReturn(List.of(ownEventKnowledge));
        when(events.findAllByStoryVersion_Id(storyId)).thenReturn(List.of(ownEvent, otherEvent));

        Evidence locked = mock(Evidence.class);
        when(locked.getKey()).thenReturn("locked-record");
        when(locked.getContentMarkdown()).thenReturn("FORBIDDEN_LOCKED_EVIDENCE_CONTENT");
        SessionEvidence lockedLink = mock(SessionEvidence.class);
        when(lockedLink.getEvidence()).thenReturn(locked);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(lockedLink));

        var presentation = new PresentedEvidenceService.PresentationContext(
                null, List.of(), List.of(), Set.of(), Set.of()
        );
        var disclosure = new DisclosurePolicy.DisclosureDecision(Set.of(), Set.of());
        String compiled = renderer.render(assembler.assemble(
                session, character, conversation, List.of("locked-record"), List.of(), presentation, disclosure
        )).instructions();

        assertThat(compiled)
                .contains("AUTHORIZED_PUBLIC_FACT", "AUTHORIZED_OWN_PRIVATE_FACT", "AUTHORIZED_OWN_EVENT")
                .doesNotContain(
                        "FORBIDDEN_OTHER_CHARACTER_FACT",
                        "FORBIDDEN_OTHER_CHARACTER_EVENT",
                        "FORBIDDEN_LOCKED_EVIDENCE_CONTENT"
                );
    }

    private AuthorizedPromptContext context(PromptScenarioFixture fixture) {
        var persona = new AuthorizedPromptContext.Persona(
                "Synthetic Witness", "Synthetic role", "guarded", "", ""
        );
        List<AuthorizedPromptContext.FactEntry> facts = fixture.facts().stream().map(item ->
                new AuthorizedPromptContext.FactEntry(
                        item.key(), item.text(), "", AuthorizedPromptContext.FactScope.valueOf(item.scope()),
                        item.mayReveal(), true
                )).toList();
        List<AuthorizedPromptContext.EventEntry> events = fixture.events().stream().map(item ->
                new AuthorizedPromptContext.EventEntry(
                        item.key(), "10:00", item.key(), item.text(),
                        AuthorizedPromptContext.EventScope.valueOf(item.scope()),
                        item.concealed(), item.coverStory()
                )).toList();
        List<AuthorizedPromptContext.EvidenceEntry> presented = evidence(fixture.presentedEvidence());
        List<AuthorizedPromptContext.EvidenceEntry> previous = evidence(fixture.previousEvidence());
        List<LlmMessage> messages = List.of(new LlmMessage("user", fixture.playerMessage()));
        if ("CASE_ASSISTANT".equals(fixture.mode())) {
            return new AuthorizedPromptContext.CaseAssistantContext(
                    "Synthetic story policy", AuthorizedPromptContext.WorldContext.empty(),
                    "Synthetic public facts", persona, facts, events,
                    presented, previous, evidence(fixture.retrievedEvidence()),
                    fixture.interviews().stream().map(item -> new AuthorizedPromptContext.InterviewExcerpt(
                            item.characterKey(), item.characterKey(), UUID.fromString(item.messageId()),
                            item.sourceType(), item.text()
                    )).toList(),
                    ConversationMemory.empty(), messages
            );
        }
        return new AuthorizedPromptContext.CharacterContext(
                "Synthetic story policy", AuthorizedPromptContext.WorldContext.empty(),
                "Synthetic public facts", persona, facts, events,
                null, presented, previous, ConversationMemory.empty(), messages
        );
    }

    private List<AuthorizedPromptContext.EvidenceEntry> evidence(
            List<PromptScenarioFixture.EvidenceSpec> entries
    ) {
        return entries.stream().map(item -> new AuthorizedPromptContext.EvidenceEntry(
                item.key(), item.key(), "", item.text()
        )).toList();
    }

    private Fact fact(String key, String text, boolean hidden) {
        Fact fact = mock(Fact.class);
        when(fact.getKey()).thenReturn(key);
        when(fact.getStatement()).thenReturn(text);
        when(fact.getDescription()).thenReturn("");
        when(fact.isHidden()).thenReturn(hidden);
        when(fact.getRelatedCharacters()).thenReturn(Set.of());
        return fact;
    }

    private StoryEvent event(String key, String text) {
        StoryEvent event = mock(StoryEvent.class);
        when(event.getKey()).thenReturn(key);
        when(event.getTitle()).thenReturn(key);
        when(event.getDescription()).thenReturn(text);
        when(event.getDisplayTime()).thenReturn("10:00");
        when(event.getEventKind()).thenReturn("TIMELINE");
        return event;
    }
}
