package com.example.detective.dto;

import java.util.UUID;

public record EvidenceSummaryResponse(
        UUID id,
        String key,
        String title,
        String type,
        boolean initiallyVisible,
        int sortOrder
) {
}
