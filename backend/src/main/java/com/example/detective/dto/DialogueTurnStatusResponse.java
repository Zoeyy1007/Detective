package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;

public record DialogueTurnStatusResponse(
        UUID turnId,
        UUID clientTurnId,
        String status,
        int attemptCount,
        String failureCode,
        String failureMessage,
        Instant processingStartedAt,
        Instant completedAt,
        Instant failedAt
) {
}
