package com.example.detective.llm;

import com.example.detective.config.LlmProperties;
import com.example.detective.prompt.DialogueMode;
import com.example.detective.prompt.DialogueResponseContract;
import com.example.detective.prompt.PromptRenderer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DialogueLlmRequestFactory {
    private final int maxOutputTokens;
    private final String promptVersion;
    private final String reasoningEffort;

    public DialogueLlmRequestFactory(LlmProperties properties) {
        this.maxOutputTokens = Math.max(1, properties.getMaxOutputTokens());
        this.promptVersion = text(properties.getPromptVersion(), "dialogue-v1");
        this.reasoningEffort = text(properties.getReasoningEffort(), "low");
    }

    public LlmRequest create(
            PromptRenderer.RenderedPrompt prompt,
            UUID storyVersionId,
            DialogueMode mode,
            String characterKey,
            UUID playerId
    ) {
        String target = mode.name().toLowerCase() + ":" + characterKey;
        String cacheKey = hash("prompt:" + promptVersion + ":" + storyVersionId + ":" + target);
        String safetyIdentifier = hash("player:" + playerId);
        return new LlmRequest(
                prompt.instructions(),
                prompt.messages(),
                maxOutputTokens,
                "detective_character_reply",
                DialogueResponseContract.schema(),
                cacheKey,
                safetyIdentifier,
                reasoningEffort,
                promptVersion,
                Map.of(
                        "story_version_id", storyVersionId.toString(),
                        "dialogue_mode", mode.name(),
                        "character_key", characterKey,
                        "prompt_version", promptVersion
                )
        );
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
