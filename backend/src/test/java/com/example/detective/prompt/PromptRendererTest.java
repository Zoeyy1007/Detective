package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.llm.LlmMessage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

class PromptRendererTest {
    @Test
    void rendersStablePolicyBeforeStoryAndDynamicContext() {
        PromptRenderer renderer = new PromptRenderer(new ByteArrayResource(
                "PLATFORM POLICY".getBytes(StandardCharsets.UTF_8)
        ));
        AuthorizedPromptContext context = new AuthorizedPromptContext(
                DialogueMode.CASE_ASSISTANT,
                "STORY POLICY",
                "PUBLIC FACTS",
                new AuthorizedPromptContext.Persona(
                        "Case Assistant", "ROLE FILE", "", "", "PERSONAL TIMELINE"
                ),
                List.of(new AuthorizedPromptContext.FactEntry(
                        "fact-1", "Known fact", "", AuthorizedPromptContext.FactScope.DISCOVERED, true, false
                )),
                List.of(),
                null,
                List.of(new AuthorizedPromptContext.EvidenceEntry(
                        "evidence-1", "Evidence", "Description", "EVIDENCE CONTENT"
                )),
                List.of(new AuthorizedPromptContext.EvidenceEntry(
                        "evidence-0", "Earlier evidence", "Earlier description", "EARLIER CONTENT"
                )),
                List.of(),
                List.of("Witness / CHARACTER: Testimony"),
                Map.of("digest", "Earlier dialogue"),
                List.of(new LlmMessage("user", "Question"))
        );

        PromptRenderer.RenderedPrompt rendered = renderer.render(context);

        assertThat(rendered.instructions())
                .containsSubsequence("PLATFORM POLICY", "STORY POLICY", "PUBLIC FACTS", "ROLE FILE")
                .contains("EVIDENCE CONTENT", "Witness / CHARACTER: Testimony", "Earlier dialogue")
                .contains("Evidence explicitly presented by the player")
                .contains("Evidence previously shown to you", "EARLIER CONTENT")
                .contains("facts field")
                .doesNotContain("Return a JSON object");
        assertThat(rendered.messages()).containsExactly(new LlmMessage("user", "Question"));
    }
}
