package com.example.detective.dto;

import java.util.List;
import java.util.UUID;

public record StoryDetailResponse(
        UUID id,
        String slug,
        int number,
        String code,
        String title,
        String description,
        UUID versionId,
        int version,
        String introMarkdown,
        String dateline,
        String locationLabel,
        String victimName,
        String incidentLocation,
        String incidentWindow,
        String initialCharacterKey,
        List<CharacterSummaryResponse> characters,
        int totalEvidence
) {
}
