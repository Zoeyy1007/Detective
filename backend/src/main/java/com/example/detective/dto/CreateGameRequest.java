package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateGameRequest(@NotBlank String storyId, @NotNull UUID clientRequestId) {
}
