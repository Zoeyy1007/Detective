package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class PromptRenderer {
    private final String platformPolicy;
    private final String characterPolicy;
    private final String caseAssistantPolicy;
    private final CharacterPromptRenderer characterRenderer;
    private final CaseAssistantPromptRenderer caseAssistantRenderer;
    private final PromptBudgeter promptBudgeter;

    public PromptRenderer(
            @Value("classpath:prompts/dialogue-policy.md") Resource platformPolicy,
            @Value("classpath:prompts/character-dialogue.md") Resource characterPolicy,
            @Value("classpath:prompts/case-assistant-dialogue.md") Resource caseAssistantPolicy,
            CharacterPromptRenderer characterRenderer,
            CaseAssistantPromptRenderer caseAssistantRenderer,
            PromptBudgeter promptBudgeter
    ) {
        this.platformPolicy = read(platformPolicy);
        this.characterPolicy = read(characterPolicy);
        this.caseAssistantPolicy = read(caseAssistantPolicy);
        this.characterRenderer = characterRenderer;
        this.caseAssistantRenderer = caseAssistantRenderer;
        this.promptBudgeter = promptBudgeter;
    }

    public RenderedPrompt render(AuthorizedPromptContext context) {
        AuthorizedPromptContext budgeted = promptBudgeter.budget(context, value -> characters(renderUnchecked(value)));
        RenderedPrompt rendered = renderUnchecked(budgeted);
        return new RenderedPrompt(rendered.instructions(), rendered.messages(), budgeted);
    }

    private RenderedPrompt renderUnchecked(AuthorizedPromptContext context) {
        return switch (context) {
            case AuthorizedPromptContext.CharacterContext character ->
                    characterRenderer.render(platformPolicy, characterPolicy, character);
            case AuthorizedPromptContext.CaseAssistantContext assistant ->
                    caseAssistantRenderer.render(platformPolicy, caseAssistantPolicy, assistant);
        };
    }

    private int characters(RenderedPrompt prompt) {
        return prompt.instructions().length() + prompt.messages().stream()
                .mapToInt(message -> message.content().length())
                .sum();
    }

    private String read(Resource resource) {
        try (var input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load a dialogue prompt policy.", exception);
        }
    }

    public record RenderedPrompt(
            String instructions,
            List<LlmMessage> messages,
            AuthorizedPromptContext authorizedContext
    ) {
        public RenderedPrompt(String instructions, List<LlmMessage> messages) {
            this(instructions, messages, null);
        }

        public RenderedPrompt {
            messages = List.copyOf(messages);
        }

        public PromptDiagnostics diagnostics() {
            return PromptDiagnostics.from(instructions, messages, authorizedContext);
        }
    }
}
