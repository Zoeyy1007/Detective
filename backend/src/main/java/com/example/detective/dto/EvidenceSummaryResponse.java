package com.example.detective.dto;

import com.example.detective.model.EvidenceCategory;
import java.util.UUID;

public record EvidenceSummaryResponse(
        UUID id,
        String key,
        String title,
        String type,
        boolean initiallyVisible,
        int sortOrder,
        EvidenceCategory category
) {
}
