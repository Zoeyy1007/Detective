package com.example.detective.dto;

import java.util.List;

public record ChatResponse(
        String reply,
        boolean demo,
        boolean solved,
        boolean shouldCompact,
        LlmUsageResponse usage,
        List<String> retrievedEvidenceIds,
        ConversationResponse conversation,
        GameStateResponse gameState
) {
}
