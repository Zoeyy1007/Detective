package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;
import java.util.List;

public record DialogueTurnStatusResponse(
        UUID turnId,
        UUID clientTurnId,
        String status,
        int attemptCount,
        String failureCode,
        String failureMessage,
        UUID errorId,
        Instant processingStartedAt,
        Instant completedAt,
        Instant failedAt,
        List<DialogueTurnAttemptResponse> attempts
) {
}
