package com.example.detective.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BackstageDtos {
    private BackstageDtos() {
    }

    public record UserSummary(
            UUID id, String email, String displayName, boolean creatorActivated,
            boolean backstageAdmin, boolean accountEnabled, Instant createdAt
    ) {
    }

    public record CreatorAccessRequest(@NotNull Boolean activated) {
    }

    public record MetricsSummary(
            long games, long dialogueCalls, long failedAttempts,
            long promptTokens, long completionTokens, long cachedInputTokens,
            long cacheWriteTokens, Double averageAttemptMs, Double averageProviderMs
    ) {
    }

    public record GameMetrics(
            UUID gameId, String storyTitle, String playerEmail, String status, Instant startedAt,
            long dialogueCalls, long failedAttempts, long promptTokens, long completionTokens,
            long cachedInputTokens, Double averageAttemptMs, Double averageProviderMs
    ) {
    }

    public record DialogueMetrics(
            UUID turnId, UUID gameId, String storyTitle, String playerEmail, String characterName,
            String status, String model, Instant startedAt, long promptTokens, long completionTokens,
            long cachedInputTokens, Double attemptMs, Double providerMs, Double retrievalMs
    ) {
    }

    public record MetricsResponse(
            MetricsSummary summary, List<GameMetrics> games, List<DialogueMetrics> dialogues
    ) {
    }
}
