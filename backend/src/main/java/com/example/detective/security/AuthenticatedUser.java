package com.example.detective.security;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id, String email, String displayName, boolean guest,
        boolean creatorActivated, boolean backstageAdmin
) {
}
