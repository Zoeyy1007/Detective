package com.example.detective.prompt;

import com.example.detective.config.LlmProperties;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.llm.LlmMessage;
import java.util.List;
import java.util.function.ToIntFunction;
import org.springframework.stereotype.Component;

@Component
public class PromptBudgeter {
    private final int maxContextCharacters;

    public PromptBudgeter(LlmProperties properties) {
        this.maxContextCharacters = Math.max(1, properties.getMaxContextCharacters());
    }

    AuthorizedPromptContext budget(
            AuthorizedPromptContext context,
            ToIntFunction<AuthorizedPromptContext> size
    ) {
        AuthorizedPromptContext current = context;
        while (size.applyAsInt(current) > maxContextCharacters) {
            AuthorizedPromptContext trimmed = trimOne(current);
            if (trimmed == current) {
                throw new InvalidGameCommandException(
                        "The mandatory dialogue context is too large. Shorten the story or persona instructions."
                );
            }
            current = trimmed;
        }
        return current;
    }

    private AuthorizedPromptContext trimOne(AuthorizedPromptContext context) {
        return switch (context) {
            case AuthorizedPromptContext.CharacterContext character -> trimCharacter(character);
            case AuthorizedPromptContext.CaseAssistantContext assistant -> trimAssistant(assistant);
        };
    }

    private AuthorizedPromptContext trimCharacter(AuthorizedPromptContext.CharacterContext context) {
        if (!context.previouslyPresentedEvidence().isEmpty()) {
            return character(context, tail(context.previouslyPresentedEvidence()),
                    context.conversationMemory(), context.recentMessages());
        }
        if (context.recentMessages().size() > 1) {
            return character(context, context.previouslyPresentedEvidence(),
                    context.conversationMemory(), tail(context.recentMessages()));
        }
        ConversationMemory memory = trimMemory(context.conversationMemory());
        if (memory != context.conversationMemory()) {
            return character(context, context.previouslyPresentedEvidence(), memory, context.recentMessages());
        }
        return context;
    }

    private AuthorizedPromptContext trimAssistant(AuthorizedPromptContext.CaseAssistantContext context) {
        if (!context.interviewExcerpts().isEmpty()) {
            return assistant(context, context.previouslyPresentedEvidence(), context.retrievedEvidence(),
                    withoutLast(context.interviewExcerpts()), context.conversationMemory(), context.recentMessages());
        }
        if (!context.retrievedEvidence().isEmpty()) {
            return assistant(context, context.previouslyPresentedEvidence(), withoutLast(context.retrievedEvidence()),
                    context.interviewExcerpts(), context.conversationMemory(), context.recentMessages());
        }
        if (!context.previouslyPresentedEvidence().isEmpty()) {
            return assistant(context, tail(context.previouslyPresentedEvidence()), context.retrievedEvidence(),
                    context.interviewExcerpts(), context.conversationMemory(), context.recentMessages());
        }
        if (context.recentMessages().size() > 1) {
            return assistant(context, context.previouslyPresentedEvidence(), context.retrievedEvidence(),
                    context.interviewExcerpts(), context.conversationMemory(), tail(context.recentMessages()));
        }
        ConversationMemory memory = trimMemory(context.conversationMemory());
        if (memory != context.conversationMemory()) {
            return assistant(context, context.previouslyPresentedEvidence(), context.retrievedEvidence(),
                    context.interviewExcerpts(), memory, context.recentMessages());
        }
        return context;
    }

    private AuthorizedPromptContext.CharacterContext character(
            AuthorizedPromptContext.CharacterContext source,
            List<AuthorizedPromptContext.EvidenceEntry> previousEvidence,
            ConversationMemory memory,
            List<LlmMessage> messages
    ) {
        return new AuthorizedPromptContext.CharacterContext(
                source.storyInstructions(), source.worldContext(), source.initialPublicFacts(), source.persona(),
                source.facts(), source.events(), source.relationships(),
                source.priorStatement(), source.presentedEvidence(), previousEvidence, memory, messages
        );
    }

    private AuthorizedPromptContext.CaseAssistantContext assistant(
            AuthorizedPromptContext.CaseAssistantContext source,
            List<AuthorizedPromptContext.EvidenceEntry> previousEvidence,
            List<AuthorizedPromptContext.EvidenceEntry> retrievedEvidence,
            List<AuthorizedPromptContext.InterviewExcerpt> interviews,
            ConversationMemory memory,
            List<LlmMessage> messages
    ) {
        return new AuthorizedPromptContext.CaseAssistantContext(
                source.storyInstructions(), source.worldContext(), source.initialPublicFacts(), source.persona(),
                source.facts(), source.events(),
                source.presentedEvidence(), previousEvidence, retrievedEvidence, interviews, memory, messages
        );
    }

    private ConversationMemory trimMemory(ConversationMemory memory) {
        if (!memory.legacyDigest().isBlank()) {
            return new ConversationMemory(memory.schemaVersion(), memory.playerMessages(), memory.speakerStatements(),
                    memory.openQuestions(), memory.discussedTopics(), "");
        }
        if (!memory.playerMessages().isEmpty()) {
            return new ConversationMemory(memory.schemaVersion(), tail(memory.playerMessages()),
                    memory.speakerStatements(), memory.openQuestions(), memory.discussedTopics(), "");
        }
        if (!memory.speakerStatements().isEmpty()) {
            return new ConversationMemory(memory.schemaVersion(), memory.playerMessages(),
                    tail(memory.speakerStatements()), memory.openQuestions(), memory.discussedTopics(), "");
        }
        if (!memory.openQuestions().isEmpty()) {
            return new ConversationMemory(memory.schemaVersion(), memory.playerMessages(), memory.speakerStatements(),
                    tail(memory.openQuestions()), memory.discussedTopics(), "");
        }
        if (!memory.discussedTopics().isEmpty()) {
            return new ConversationMemory(memory.schemaVersion(), memory.playerMessages(), memory.speakerStatements(),
                    memory.openQuestions(), tail(memory.discussedTopics()), "");
        }
        return memory;
    }

    private <T> List<T> tail(List<T> values) {
        return List.copyOf(values.subList(1, values.size()));
    }

    private <T> List<T> withoutLast(List<T> values) {
        return List.copyOf(values.subList(0, values.size() - 1));
    }
}
