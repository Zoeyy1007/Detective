package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import java.util.List;
import java.util.UUID;

public sealed interface AuthorizedPromptContext
        permits AuthorizedPromptContext.CharacterContext, AuthorizedPromptContext.CaseAssistantContext {
    DialogueMode mode();

    String storyInstructions();

    WorldContext worldContext();

    String initialPublicFacts();

    Persona persona();

    List<FactEntry> facts();

    List<EventEntry> events();

    List<EvidenceEntry> presentedEvidence();

    List<EvidenceEntry> previouslyPresentedEvidence();

    ConversationMemory conversationMemory();

    List<LlmMessage> recentMessages();

    record CharacterContext(
            String storyInstructions,
            WorldContext worldContext,
            String initialPublicFacts,
            Persona persona,
            List<FactEntry> facts,
            List<EventEntry> events,
            List<RelationshipEntry> relationships,
            EvidenceEntry priorStatement,
            List<EvidenceEntry> presentedEvidence,
            List<EvidenceEntry> previouslyPresentedEvidence,
            ConversationMemory conversationMemory,
            List<LlmMessage> recentMessages
    ) implements AuthorizedPromptContext {
        public CharacterContext {
            storyInstructions = text(storyInstructions);
            worldContext = worldContext == null ? WorldContext.empty() : worldContext;
            initialPublicFacts = text(initialPublicFacts);
            facts = List.copyOf(facts);
            events = List.copyOf(events);
            relationships = List.copyOf(relationships);
            presentedEvidence = List.copyOf(presentedEvidence);
            previouslyPresentedEvidence = List.copyOf(previouslyPresentedEvidence);
            conversationMemory = conversationMemory == null ? ConversationMemory.empty() : conversationMemory;
            recentMessages = List.copyOf(recentMessages);
        }

        public CharacterContext(
                String storyInstructions, WorldContext worldContext, String initialPublicFacts,
                Persona persona, List<FactEntry> facts, List<EventEntry> events,
                EvidenceEntry priorStatement, List<EvidenceEntry> presentedEvidence,
                List<EvidenceEntry> previouslyPresentedEvidence, ConversationMemory conversationMemory,
                List<LlmMessage> recentMessages
        ) {
            this(storyInstructions, worldContext, initialPublicFacts, persona, facts, events, List.of(),
                    priorStatement, presentedEvidence, previouslyPresentedEvidence, conversationMemory, recentMessages);
        }

        @Override
        public DialogueMode mode() {
            return DialogueMode.CHARACTER;
        }
    }

    record CaseAssistantContext(
            String storyInstructions,
            WorldContext worldContext,
            String initialPublicFacts,
            Persona persona,
            List<FactEntry> facts,
            List<EventEntry> events,
            List<EvidenceEntry> presentedEvidence,
            List<EvidenceEntry> previouslyPresentedEvidence,
            List<EvidenceEntry> retrievedEvidence,
            List<InterviewExcerpt> interviewExcerpts,
            ConversationMemory conversationMemory,
            List<LlmMessage> recentMessages
    ) implements AuthorizedPromptContext {
        public CaseAssistantContext {
            storyInstructions = text(storyInstructions);
            worldContext = worldContext == null ? WorldContext.empty() : worldContext;
            initialPublicFacts = text(initialPublicFacts);
            facts = List.copyOf(facts);
            events = List.copyOf(events);
            presentedEvidence = List.copyOf(presentedEvidence);
            previouslyPresentedEvidence = List.copyOf(previouslyPresentedEvidence);
            retrievedEvidence = List.copyOf(retrievedEvidence);
            interviewExcerpts = List.copyOf(interviewExcerpts);
            conversationMemory = conversationMemory == null ? ConversationMemory.empty() : conversationMemory;
            recentMessages = List.copyOf(recentMessages);
        }

        @Override
        public DialogueMode mode() {
            return DialogueMode.CASE_ASSISTANT;
        }
    }

    record WorldContext(String setting, String socialNorms, String worldRules) {
        public WorldContext {
            setting = text(setting);
            socialNorms = text(socialNorms);
            worldRules = text(worldRules);
        }

        public static WorldContext empty() {
            return new WorldContext("", "", "");
        }
    }

    record Persona(
            String name,
            String role,
            String personality,
            String privateBackground,
            String personalTimeline
    ) {
        public Persona {
            name = text(name);
            role = text(role);
            personality = text(personality);
            privateBackground = text(privateBackground);
            personalTimeline = text(personalTimeline);
        }
    }

    record FactEntry(
            String key,
            String statement,
            String description,
            FactScope scope,
            boolean mayReveal,
            boolean directlyRelated
    ) {
        public FactEntry {
            key = text(key);
            statement = text(statement);
            description = text(description);
        }
    }

    enum FactScope {
        PUBLIC,
        PERSONAL,
        DISCOVERED
    }

    record EventEntry(
            String key,
            String displayTime,
            String title,
            String description,
            EventScope scope,
            boolean concealed,
            String coverStory
    ) {
        public EventEntry {
            key = text(key);
            displayTime = text(displayTime);
            title = text(title);
            description = text(description);
            coverStory = text(coverStory);
        }
    }

    enum EventScope {
        PUBLIC,
        PERSONAL,
        DISCOVERED
    }

    record RelationshipEntry(
            String knownCharacterName, String relationshipLabel, String viewOfCharacter,
            List<FactEntry> relatedFacts, List<RelationshipEventEntry> relatedEvents
    ) {
        public RelationshipEntry {
            knownCharacterName = text(knownCharacterName);
            relationshipLabel = text(relationshipLabel);
            viewOfCharacter = text(viewOfCharacter);
            relatedFacts = List.copyOf(relatedFacts);
            relatedEvents = List.copyOf(relatedEvents);
        }
    }

    record RelationshipEventEntry(String eventTitle, String interpretation) {
        public RelationshipEventEntry {
            eventTitle = text(eventTitle);
            interpretation = text(interpretation);
        }
    }

    record EvidenceEntry(String key, String title, String description, String content) {
        public EvidenceEntry {
            key = text(key);
            title = text(title);
            description = text(description);
            content = text(content);
        }
    }

    record InterviewExcerpt(
            String characterKey,
            String characterName,
            UUID messageId,
            String sourceType,
            String content
    ) {
        public InterviewExcerpt {
            characterKey = text(characterKey);
            characterName = text(characterName);
            sourceType = text(sourceType);
            content = text(content);
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
