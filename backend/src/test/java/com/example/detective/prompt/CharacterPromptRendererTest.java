package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.llm.LlmMessage;
import java.util.List;
import org.junit.jupiter.api.Test;

class CharacterPromptRendererTest {
    @Test
    void rendersOnlyWitnessScopedSections() {
        AuthorizedPromptContext.CharacterContext context = new AuthorizedPromptContext.CharacterContext(
                "STORY", "PUBLIC", new AuthorizedPromptContext.Persona(
                        "Witness", "ROLE", "guarded", "PRIVATE", "TIMELINE"
                ),
                List.of(), List.of(),
                new AuthorizedPromptContext.EvidenceEntry("statement", "Statement", "", "PRIOR"),
                List.of(), List.of(),
                new ConversationMemory(1,
                        List.of(new ConversationMemory.SourcedStatement("The player accused me.", "player-1")),
                        List.of(new ConversationMemory.SourcedStatement("I denied it.", "witness-1")),
                        List.of(), List.of(), ""),
                List.of(new LlmMessage("user", "Question"))
        );

        PromptRenderer.RenderedPrompt prompt = new CharacterPromptRenderer().render(
                "PLATFORM", "WITNESS POLICY", context
        );

        assertThat(prompt.instructions())
                .contains("WITNESS POLICY", "PRIOR", "Player messages (unverified", "I denied it.")
                .doesNotContain("player-1", "witness-1")
                .doesNotContain("Retrieved witness exchanges", "Retrieved currently unlocked evidence",
                        "Case Assistant dialogue policy");
    }
}
