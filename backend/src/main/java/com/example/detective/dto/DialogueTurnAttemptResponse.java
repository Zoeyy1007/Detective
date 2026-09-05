package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;

public record DialogueTurnAttemptResponse(
        UUID attemptId,
        int attemptNumber,
        long expectedContextRevision,
        String status,
        String failureCode,
        String failureMessage,
        UUID errorId,
        String providerResponseId,
        Instant processingStartedAt,
        Instant completedAt,
        Instant failedAt
) {
}
