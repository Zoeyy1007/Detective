package com.example.detective.prompt;

import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.llm.LlmMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class PromptRenderer {
    private static final int MAX_CONTEXT_CHARACTERS = 120_000;
    private final String platformPolicy;
    private final String characterPolicy;
    private final String caseAssistantPolicy;
    private final CharacterPromptRenderer characterRenderer;
    private final CaseAssistantPromptRenderer caseAssistantRenderer;

    public PromptRenderer(
            @Value("classpath:prompts/dialogue-policy.md") Resource platformPolicy,
            @Value("classpath:prompts/character-dialogue.md") Resource characterPolicy,
            @Value("classpath:prompts/case-assistant-dialogue.md") Resource caseAssistantPolicy,
            CharacterPromptRenderer characterRenderer,
            CaseAssistantPromptRenderer caseAssistantRenderer
    ) {
        this.platformPolicy = read(platformPolicy);
        this.characterPolicy = read(characterPolicy);
        this.caseAssistantPolicy = read(caseAssistantPolicy);
        this.characterRenderer = characterRenderer;
        this.caseAssistantRenderer = caseAssistantRenderer;
    }

    public RenderedPrompt render(AuthorizedPromptContext context) {
        return switch (context) {
            case AuthorizedPromptContext.CharacterContext character ->
                    characterRenderer.render(platformPolicy, characterPolicy, character);
            case AuthorizedPromptContext.CaseAssistantContext assistant ->
                    caseAssistantRenderer.render(platformPolicy, caseAssistantPolicy, assistant);
        };
    }

    private String read(Resource resource) {
        try (var input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load a dialogue prompt policy.", exception);
        }
    }

    public record RenderedPrompt(String instructions, List<LlmMessage> messages) {
        public RenderedPrompt {
            messages = List.copyOf(messages);
            int characters = instructions.length() + messages.stream()
                    .mapToInt(message -> message.content().length())
                    .sum();
            if (characters > MAX_CONTEXT_CHARACTERS) {
                throw new InvalidGameCommandException(
                        "The authorized dialogue context is too large. Shorten imported conversations or evidence."
                );
            }
        }
    }
}
