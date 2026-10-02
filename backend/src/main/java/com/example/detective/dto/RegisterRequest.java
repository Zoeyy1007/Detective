package com.example.detective.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Email @NotBlank @Size(max = 320) String email,
        @NotBlank @Size(max = 160) String displayName,
        @NotBlank @Size(min = 15, max = 128) String password
) {
}
