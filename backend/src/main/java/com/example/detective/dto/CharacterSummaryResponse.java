package com.example.detective.dto;

import java.util.UUID;

public record CharacterSummaryResponse(
        UUID id,
        String key,
        String name,
        String initials,
        String type,
        String publicDescription,
        String openingMessage,
        int sortOrder
) {
}
