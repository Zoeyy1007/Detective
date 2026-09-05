package com.example.detective.exception;

import java.util.UUID;

public class DialogueCompletionException extends RuntimeException {
    private final UUID errorId;

    public DialogueCompletionException(UUID errorId, Throwable cause) {
        super("The dialogue turn could not be completed.", cause);
        this.errorId = errorId;
    }

    public UUID getErrorId() {
        return errorId;
    }
}
