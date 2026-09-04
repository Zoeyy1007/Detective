package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ChatMessageRequest(
        @NotBlank @Size(max = 6000) String message,
        @Size(max = 20) List<@NotBlank @Size(max = 180) String> presentedEvidenceKeys
) {
    public ChatMessageRequest {
        presentedEvidenceKeys = presentedEvidenceKeys == null ? List.of() : List.copyOf(presentedEvidenceKeys);
    }
}
