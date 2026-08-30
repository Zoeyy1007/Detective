package com.example.detective.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record GameEventResponse(
        UUID id,
        String key,
        String type,
        Map<String, Object> payload,
        Instant occurredAt
) {
}
