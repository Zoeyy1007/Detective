package com.example.detective.dto;

import java.util.UUID;

public record StorySummaryResponse(
        UUID id,
        String slug,
        int number,
        String code,
        String title
) {
}
