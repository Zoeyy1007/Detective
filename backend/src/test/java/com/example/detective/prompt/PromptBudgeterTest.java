package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.config.LlmProperties;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.llm.LlmMessage;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PromptBudgeterTest {
    @Test
    void removesWholeRetrievedRecordsBeforeConversationHistory() {
        PromptBudgeter budgeter = budgeter(3);
        AuthorizedPromptContext.CaseAssistantContext context = assistantContext(
                List.of(evidence("best"), evidence("lowest")),
                List.of(interview("best"), interview("lowest")),
                List.of(new LlmMessage("assistant", "old"), new LlmMessage("user", "current"))
        );

        AuthorizedPromptContext.CaseAssistantContext budgeted =
                (AuthorizedPromptContext.CaseAssistantContext) budgeter.budget(context, this::optionalRecords);

        assertThat(budgeted.interviewExcerpts()).extracting(AuthorizedPromptContext.InterviewExcerpt::content)
                .containsExactly("best");
        assertThat(budgeted.retrievedEvidence()).extracting(AuthorizedPromptContext.EvidenceEntry::key)
                .containsExactly("best", "lowest");
        assertThat(budgeted.recentMessages()).hasSize(2);
    }

    @Test
    void neverRemovesMandatoryDisclosureContext() {
        PromptBudgeter budgeter = budgeter(1);
        AuthorizedPromptContext.CharacterContext context = new AuthorizedPromptContext.CharacterContext(
                "story", AuthorizedPromptContext.WorldContext.empty(), "public",
                new AuthorizedPromptContext.Persona("Witness", "role", "personality", "secret", "timeline"),
                List.of(new AuthorizedPromptContext.FactEntry(
                        "secret", "Private fact", "", AuthorizedPromptContext.FactScope.PERSONAL, false, true
                )),
                List.of(new AuthorizedPromptContext.EventEntry(
                        "hidden", "10:00", "Hidden event", "description",
                        AuthorizedPromptContext.EventScope.PERSONAL, true, "cover story"
                )),
                evidence("statement"), List.of(evidence("current")), List.of(),
                ConversationMemory.empty(), List.of(new LlmMessage("user", "current"))
        );

        assertThatThrownBy(() -> budgeter.budget(context, ignored -> 2))
                .isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("mandatory dialogue context");
    }

    private int optionalRecords(AuthorizedPromptContext value) {
        AuthorizedPromptContext.CaseAssistantContext context =
                (AuthorizedPromptContext.CaseAssistantContext) value;
        return context.interviewExcerpts().size() + context.retrievedEvidence().size();
    }

    private PromptBudgeter budgeter(int maximum) {
        LlmProperties properties = new LlmProperties();
        properties.setMaxContextCharacters(maximum);
        return new PromptBudgeter(properties);
    }

    private AuthorizedPromptContext.CaseAssistantContext assistantContext(
            List<AuthorizedPromptContext.EvidenceEntry> evidence,
            List<AuthorizedPromptContext.InterviewExcerpt> interviews,
            List<LlmMessage> messages
    ) {
        return new AuthorizedPromptContext.CaseAssistantContext(
                "story", AuthorizedPromptContext.WorldContext.empty(), "public",
                new AuthorizedPromptContext.Persona("Assistant", "role", "", "", ""),
                List.of(), List.of(), List.of(), List.of(), evidence, interviews,
                ConversationMemory.empty(), messages
        );
    }

    private AuthorizedPromptContext.EvidenceEntry evidence(String key) {
        return new AuthorizedPromptContext.EvidenceEntry(key, key, "", "content");
    }

    private AuthorizedPromptContext.InterviewExcerpt interview(String content) {
        return new AuthorizedPromptContext.InterviewExcerpt(
                "witness", "Witness", UUID.randomUUID(), "WITNESS_TESTIMONY", content
        );
    }
}
