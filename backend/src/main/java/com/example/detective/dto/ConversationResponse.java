package com.example.detective.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        String characterId,
        String characterName,
        String status,
        List<ConversationMessageResponse> messages,
        Map<String, Object> summary
) {
}
