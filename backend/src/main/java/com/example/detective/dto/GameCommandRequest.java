package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GameCommandRequest(
        @NotBlank String action,
        @Size(max = 160)
        String characterId
) {
}
