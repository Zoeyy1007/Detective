package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;

public record AuthResponse(
        String token,
        Instant expiresAt,
        UUID userId,
        String email,
        String displayName,
        boolean creatorActivated,
        boolean backstageAdmin
) {
}
