package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessageRequest(
        @NotBlank @Size(max = 6000) String message,
        @Size(max = 180) String presentedEvidenceKey
) {
}
