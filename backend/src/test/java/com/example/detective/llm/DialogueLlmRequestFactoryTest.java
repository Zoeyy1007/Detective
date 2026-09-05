package com.example.detective.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.config.LlmProperties;
import com.example.detective.prompt.DialogueMode;
import com.example.detective.prompt.PromptRenderer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DialogueLlmRequestFactoryTest {
    @Test
    void separatesCacheRoutingFromStablePlayerSafetyIdentity() {
        LlmProperties properties = new LlmProperties();
        properties.setPromptVersion("dialogue-v7");
        DialogueLlmRequestFactory factory = new DialogueLlmRequestFactory(properties);
        UUID storyVersionId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        PromptRenderer.RenderedPrompt prompt = new PromptRenderer.RenderedPrompt(
                "instructions", List.of(new LlmMessage("user", "question"))
        );

        LlmRequest first = factory.create(prompt, storyVersionId, DialogueMode.CHARACTER, "alice", playerId);
        LlmRequest samePrefix = factory.create(prompt, storyVersionId, DialogueMode.CHARACTER, "alice", playerId);
        LlmRequest otherCharacter = factory.create(
                prompt, storyVersionId, DialogueMode.CHARACTER, "bob", playerId
        );
        LlmRequest otherPlayer = factory.create(
                prompt, storyVersionId, DialogueMode.CHARACTER, "alice", UUID.randomUUID()
        );

        assertThat(first.promptCacheKey()).isEqualTo(samePrefix.promptCacheKey()).hasSize(64);
        assertThat(first.promptCacheKey()).isEqualTo(otherPlayer.promptCacheKey());
        assertThat(first.promptCacheKey()).isNotEqualTo(otherCharacter.promptCacheKey());
        assertThat(first.safetyIdentifier()).isEqualTo(samePrefix.safetyIdentifier()).hasSize(64);
        assertThat(first.safetyIdentifier()).isEqualTo(otherCharacter.safetyIdentifier());
        assertThat(first.safetyIdentifier()).isNotEqualTo(otherPlayer.safetyIdentifier());
        assertThat(first.promptCacheKey()).doesNotContain(storyVersionId.toString(), playerId.toString());
        assertThat(first.safetyIdentifier()).doesNotContain(playerId.toString());
        assertThat(first.metadata()).containsEntry("prompt_version", "dialogue-v7");
    }
}
