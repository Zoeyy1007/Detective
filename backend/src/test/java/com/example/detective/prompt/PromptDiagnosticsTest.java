package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.llm.LlmMessage;
import java.util.List;
import org.junit.jupiter.api.Test;

class PromptDiagnosticsTest {
    @Test
    void reportsOnlySectionNamesIdentifiersAndSizes() {
        String secret = "FORBIDDEN_PRIVATE_NARRATIVE";
        var context = new AuthorizedPromptContext.CharacterContext(
                secret,
                AuthorizedPromptContext.WorldContext.empty(),
                "Public",
                new AuthorizedPromptContext.Persona("Witness", "Role", "", "", ""),
                List.of(new AuthorizedPromptContext.FactEntry(
                        "fact-id", secret, "", AuthorizedPromptContext.FactScope.PERSONAL, false, true
                )),
                List.of(new AuthorizedPromptContext.EventEntry(
                        "event-id", "10:00", "Event", secret,
                        AuthorizedPromptContext.EventScope.PERSONAL, true, "cover"
                )),
                null,
                List.of(new AuthorizedPromptContext.EvidenceEntry("evidence-id", "Evidence", "", secret)),
                List.of(), ConversationMemory.empty(), List.of(new LlmMessage("user", secret))
        );
        PromptRenderer.RenderedPrompt prompt = new PromptRenderer.RenderedPrompt(
                "## Platform dialogue policy\n" + secret,
                List.of(new LlmMessage("user", secret)),
                context
        );

        PromptDiagnostics diagnostics = prompt.diagnostics();

        assertThat(diagnostics.mode()).isEqualTo("CHARACTER");
        assertThat(diagnostics.sectionNames()).containsExactly("Platform dialogue policy");
        assertThat(diagnostics.factKeys()).containsExactly("fact-id");
        assertThat(diagnostics.eventKeys()).containsExactly("event-id");
        assertThat(diagnostics.sourceIds()).containsExactly("evidence-id");
        assertThat(diagnostics.toString()).doesNotContain(secret);
        assertThat(diagnostics.totalCharacters()).isPositive();
    }
}
