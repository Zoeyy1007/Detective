package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CaseAssistantPromptRendererTest {
    @Test
    void preservesRecordTestimonyAndClaimProvenance() {
        UUID testimonyId = UUID.randomUUID();
        UUID claimId = UUID.randomUUID();
        AuthorizedPromptContext.CaseAssistantContext context = new AuthorizedPromptContext.CaseAssistantContext(
                "STORY", AuthorizedPromptContext.WorldContext.empty(), "PUBLIC",
                new AuthorizedPromptContext.Persona(
                        "Case Assistant", "ROLE", "", "", ""
                ),
                List.of(), List.of(), List.of(), List.of(),
                List.of(new AuthorizedPromptContext.EvidenceEntry(
                        "access-log", "Access Log", "", "The terminal was used."
                )),
                List.of(
                        new AuthorizedPromptContext.InterviewExcerpt(
                                "alice", "Alice", testimonyId, "WITNESS_TESTIMONY", "I saw the terminal."
                        ),
                        new AuthorizedPromptContext.InterviewExcerpt(
                                "alice", "Alice", claimId, "PLAYER_CLAIM", "Alice erased the log."
                        )
                ),
                ConversationMemory.empty(), List.of()
        );

        PromptRenderer.RenderedPrompt prompt = new CaseAssistantPromptRenderer().render(
                "PLATFORM", "ASSISTANT POLICY", context
        );

        assertThat(prompt.instructions())
                .contains("access-log", testimonyId.toString(), "WITNESS_TESTIMONY",
                        claimId.toString(), "PLAYER_CLAIM")
                .doesNotContain("PRIVATE INSTRUCTION");
    }
}
