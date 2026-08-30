package com.example.detective.dto;

import java.util.List;
import java.util.UUID;

public record StoryDetailResponse(
        UUID id,
        String slug,
        int number,
        String code,
        String title,
        int version,
        String dateline,
        String locationLabel,
        String victimName,
        String incidentLocation,
        String incidentWindow,
        List<CharacterSummaryResponse> characters,
        List<EvidenceSummaryResponse> evidence,
        long ruleCount
) {
}
