package com.example.detective.dto;

import java.util.UUID;

public record StorySummaryResponse(
        UUID id,
        String slug,
        int number,
        String code,
        String title,
        String description,
        String locationLabel,
        String victimName,
        String incidentLocation,
        String incidentWindow,
        int characterCount,
        int totalEvidence,
        int initialEvidenceCount
) {
}
