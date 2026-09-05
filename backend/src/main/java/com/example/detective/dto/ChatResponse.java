package com.example.detective.dto;

import java.util.List;
import java.util.UUID;

public record ChatResponse(
        UUID turnId,
        UUID clientTurnId,
        boolean replayed,
        String reply,
        boolean demo,
        boolean solved,
        boolean shouldCompact,
        LlmUsageResponse usage,
        double providerMs,
        double retrievalMs,
        List<String> retrievedEvidenceIds,
        ConversationResponse conversation,
        GameStateResponse gameState
) {
}
