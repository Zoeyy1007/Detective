package com.example.detective.exception;

import java.util.UUID;

public record DialogueFailure(String code, String publicMessage, UUID errorId) {
    public static DialogueFailure from(RuntimeException exception) {
        if (exception instanceof DialogueTurnConflictException conflict) {
            return new DialogueFailure(conflict.getCode(), conflict.getMessage(), null);
        }
        if (exception instanceof InvalidModelResponseException invalid) {
            return new DialogueFailure(
                    "MODEL_OUTPUT_INVALID",
                    "The language-model response could not be validated.",
                    invalid.getErrorId()
            );
        }
        if (exception instanceof LlmProviderException provider) {
            return new DialogueFailure(
                    "LLM_PROVIDER_ERROR",
                    "The language-model provider could not complete the request.",
                    provider.getErrorId()
            );
        }
        return new DialogueFailure(
                "COMPLETION_ERROR",
                "The dialogue turn could not be completed.",
                UUID.randomUUID()
        );
    }
}
