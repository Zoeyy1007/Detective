package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String code,
        UUID turnId,
        UUID errorId
) {
}
