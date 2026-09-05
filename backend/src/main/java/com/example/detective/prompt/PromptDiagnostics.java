package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record PromptDiagnostics(
        String mode,
        List<String> sectionNames,
        Set<String> factKeys,
        Set<String> eventKeys,
        Set<String> sourceIds,
        int instructionCharacters,
        int messageCharacters
) {
    public PromptDiagnostics {
        sectionNames = List.copyOf(sectionNames);
        factKeys = Set.copyOf(factKeys);
        eventKeys = Set.copyOf(eventKeys);
        sourceIds = Set.copyOf(sourceIds);
    }

    static PromptDiagnostics from(
            String instructions, List<LlmMessage> messages, AuthorizedPromptContext context
    ) {
        List<String> sections = instructions.lines()
                .filter(line -> line.startsWith("## "))
                .map(line -> line.substring(3).trim())
                .toList();
        Set<String> facts = new LinkedHashSet<>();
        Set<String> events = new LinkedHashSet<>();
        Set<String> sources = new LinkedHashSet<>();
        String mode = "UNKNOWN";
        if (context != null) {
            mode = context.mode().name();
            context.facts().forEach(item -> facts.add(item.key()));
            context.events().forEach(item -> events.add(item.key()));
            context.presentedEvidence().forEach(item -> sources.add(item.key()));
            context.previouslyPresentedEvidence().forEach(item -> sources.add(item.key()));
            if (context instanceof AuthorizedPromptContext.CharacterContext character
                    && character.priorStatement() != null) {
                sources.add(character.priorStatement().key());
            }
            if (context instanceof AuthorizedPromptContext.CaseAssistantContext assistant) {
                assistant.retrievedEvidence().forEach(item -> sources.add(item.key()));
                assistant.interviewExcerpts().forEach(item -> sources.add(item.messageId().toString()));
            }
        }
        int messageCharacters = messages.stream().mapToInt(item -> item.content().length()).sum();
        return new PromptDiagnostics(
                mode, sections, facts, events, sources, instructions.length(), messageCharacters
        );
    }

    public int totalCharacters() {
        return instructionCharacters + messageCharacters;
    }
}
