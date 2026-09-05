package com.example.detective.exception;

import java.util.UUID;

public class LlmProviderException extends RuntimeException {
    private final UUID errorId = UUID.randomUUID();

    public LlmProviderException(String message) {
        super(message);
    }

    public LlmProviderException(String message, Throwable cause) {
        super(message, cause);
    }

    public UUID getErrorId() {
        return errorId;
    }
}
