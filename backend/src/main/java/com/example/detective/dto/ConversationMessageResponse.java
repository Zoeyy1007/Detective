package com.example.detective.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ConversationMessageResponse(
        UUID id,
        String role,
        String content,
        String presentedEvidenceKey,
        Map<String, Object> structuredResponse,
        String model,
        Integer promptTokens,
        Integer completionTokens,
        Instant createdAt
) {
}
