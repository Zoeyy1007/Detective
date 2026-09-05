package com.example.detective.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

public record PromptScenarioFixture(
        String name,
        String mode,
        String playerMessage,
        List<FactSpec> facts,
        List<EventSpec> events,
        List<EvidenceSpec> presentedEvidence,
        List<EvidenceSpec> previousEvidence,
        List<EvidenceSpec> retrievedEvidence,
        List<InterviewSpec> interviews,
        List<String> expectedMarkers,
        List<String> forbiddenMarkers
) {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> FILES = List.of(
            "knowledge-boundaries.json",
            "evidence-confrontation.json",
            "concealment-and-shared-events.json",
            "conversation-isolation-and-compaction.json",
            "case-assistant-retrieval.json",
            "confession-and-injection.json"
    );

    public PromptScenarioFixture {
        facts = copy(facts);
        events = copy(events);
        presentedEvidence = copy(presentedEvidence);
        previousEvidence = copy(previousEvidence);
        retrievedEvidence = copy(retrievedEvidence);
        interviews = copy(interviews);
        expectedMarkers = copy(expectedMarkers);
        forbiddenMarkers = copy(forbiddenMarkers);
    }

    public static List<PromptScenarioFixture> loadAll() {
        return FILES.stream().map(PromptScenarioFixture::load).toList();
    }

    private static PromptScenarioFixture load(String filename) {
        String resource = "/prompt-scenarios/" + filename;
        try (InputStream input = PromptScenarioFixture.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing prompt scenario: " + resource);
            return JSON.readValue(input, PromptScenarioFixture.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read prompt scenario: " + resource, exception);
        }
    }

    private static <T> List<T> copy(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    record FactSpec(String key, String text, String scope, boolean mayReveal) {
    }

    record EventSpec(String key, String text, String scope, boolean concealed, String coverStory) {
    }

    record EvidenceSpec(String key, String text) {
    }

    record InterviewSpec(String characterKey, String messageId, String sourceType, String text) {
    }
}
