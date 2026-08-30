package com.example.detective.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateGameRequest(@NotBlank String storyId) {
}
