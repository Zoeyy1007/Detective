package com.example.detective.dto;

import java.time.Instant;
import java.util.UUID;

public record AuthResponse(
        Instant expiresAt,
        UUID userId,
        String email,
        String displayName,
        boolean guest,
        boolean creatorActivated,
        boolean backstageAdmin
) {
}
