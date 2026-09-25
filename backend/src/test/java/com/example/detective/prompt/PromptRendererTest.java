package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.exception.InvalidGameCommandException;

import com.example.detective.config.LlmProperties;
import com.example.detective.llm.LlmMessage;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

class PromptRendererTest {
    @Test
    void rendersStablePolicyBeforeStoryAndDynamicContext() {
        PromptRenderer renderer = new PromptRenderer(
                resource("PLATFORM POLICY"), resource("CHARACTER POLICY"), resource("ASSISTANT POLICY"),
                new CharacterPromptRenderer(), new CaseAssistantPromptRenderer(), budgeter(120_000)
        );
        AuthorizedPromptContext context = new AuthorizedPromptContext.CaseAssistantContext(
                "STORY POLICY",
                new AuthorizedPromptContext.WorldContext("WORLD SETTING", "SOCIAL NORMS", "WORLD RULES"),
                "PUBLIC FACTS",
                new AuthorizedPromptContext.Persona(
                        "Case Assistant", "ROLE FILE", "", "", "PERSONAL TIMELINE"
                ),
                List.of(new AuthorizedPromptContext.FactEntry(
                        "fact-1", "Known fact", "", AuthorizedPromptContext.FactScope.DISCOVERED, true, false
                )),
                List.of(),
                List.of(new AuthorizedPromptContext.EvidenceEntry(
                        "evidence-1", "Evidence", "Description", "EVIDENCE CONTENT"
                )),
                List.of(new AuthorizedPromptContext.EvidenceEntry(
                        "evidence-0", "Earlier evidence", "Earlier description", "EARLIER CONTENT"
                )),
                List.of(),
                List.of(new AuthorizedPromptContext.InterviewExcerpt(
                        "witness", "Witness", UUID.randomUUID(), "WITNESS_TESTIMONY", "Testimony"
                )),
                new ConversationMemory(
                        1, List.of(), List.of(), List.of(), List.of(), "Earlier dialogue"
                ),
                List.of(new LlmMessage("user", "Question"))
        );

        PromptRenderer.RenderedPrompt rendered = renderer.render(context);

        assertThat(rendered.instructions())
                .containsSubsequence("PLATFORM POLICY", "ASSISTANT POLICY", "STORY POLICY", "WORLD SETTING",
                        "SOCIAL NORMS", "WORLD RULES", "PUBLIC FACTS", "ROLE FILE")
                .contains("EVIDENCE CONTENT", "WITNESS_TESTIMONY", "Testimony", "Earlier dialogue")
                .contains("Evidence explicitly presented by the player")
                .contains("Evidence previously discussed with you", "EARLIER CONTENT")
                .contains("facts contains")
                .doesNotContain("Return a JSON object");
        assertThat(rendered.messages()).containsExactly(new LlmMessage("user", "Question"));
    }

    @Test
    void rejectsAnAggregatePromptThatExceedsTheContextBudget() {
        PromptRenderer renderer = new PromptRenderer(
                resource("PLATFORM POLICY"), resource("CHARACTER POLICY"), resource("ASSISTANT POLICY"),
                new CharacterPromptRenderer(), new CaseAssistantPromptRenderer(), budgeter(100)
        );
        AuthorizedPromptContext context = new AuthorizedPromptContext.CharacterContext(
                "x".repeat(101), AuthorizedPromptContext.WorldContext.empty(), "",
                new AuthorizedPromptContext.Persona("Witness", "", "", "", ""),
                List.of(), List.of(), null, List.of(), List.of(), ConversationMemory.empty(),
                List.of(new LlmMessage("user", "current"))
        );

        assertThatThrownBy(() -> renderer.render(context))
                .isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("mandatory dialogue context");
    }

    private ByteArrayResource resource(String value) {
        return new ByteArrayResource(value.getBytes(StandardCharsets.UTF_8));
    }

    private PromptBudgeter budgeter(int maximum) {
        LlmProperties properties = new LlmProperties();
        properties.setMaxContextCharacters(maximum);
        return new PromptBudgeter(properties);
    }
}
