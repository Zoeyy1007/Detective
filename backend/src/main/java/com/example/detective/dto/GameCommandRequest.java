package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record GameCommandRequest(
        @NotNull UUID commandId,
        @NotBlank String action,
        @Size(max = 160)
        String characterId
) {
}
