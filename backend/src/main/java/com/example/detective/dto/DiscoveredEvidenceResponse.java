package com.example.detective.dto;

import com.example.detective.model.EvidenceCategory;
import java.time.Instant;
import java.util.UUID;

public record DiscoveredEvidenceResponse(
        UUID id,
        String evidenceId,
        String title,
        String description,
        String type,
        String contentMarkdown,
        String fileUrl,
        String sourceType,
        String sourceKey,
        Instant discoveredAt,
        EvidenceCategory category
) {
}
