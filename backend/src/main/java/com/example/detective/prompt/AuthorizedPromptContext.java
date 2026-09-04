package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record AuthorizedPromptContext(
        DialogueMode mode,
        String storyInstructions,
        String publicFacts,
        Persona persona,
        List<FactEntry> facts,
        List<EventEntry> events,
        EvidenceEntry priorStatement,
        List<EvidenceEntry> presentedEvidence,
        List<EvidenceEntry> previouslyPresentedEvidence,
        List<EvidenceEntry> retrievedEvidence,
        List<String> interviewExcerpts,
        Map<String, Object> conversationSummary,
        List<LlmMessage> recentMessages
) {
    public AuthorizedPromptContext {
        storyInstructions = text(storyInstructions);
        publicFacts = text(publicFacts);
        facts = List.copyOf(facts);
        events = List.copyOf(events);
        presentedEvidence = List.copyOf(presentedEvidence);
        previouslyPresentedEvidence = List.copyOf(previouslyPresentedEvidence);
        retrievedEvidence = List.copyOf(retrievedEvidence);
        interviewExcerpts = List.copyOf(interviewExcerpts);
        conversationSummary = Collections.unmodifiableMap(new LinkedHashMap<>(conversationSummary));
        recentMessages = List.copyOf(recentMessages);
    }

    public record Persona(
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

    public record FactEntry(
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

    public enum FactScope {
        PUBLIC,
        PERSONAL,
        DISCOVERED
    }

    public record EventEntry(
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

    public enum EventScope {
        PUBLIC,
        PERSONAL,
        DISCOVERED
    }

    public record EvidenceEntry(String key, String title, String description, String content) {
        public EvidenceEntry {
            key = text(key);
            title = text(title);
            description = text(description);
            content = text(content);
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
