package com.example.detective.exception;

import java.util.UUID;

public class DialogueTurnConflictException extends RuntimeException {
    private final String code;
    private final UUID turnId;

    public DialogueTurnConflictException(String code, UUID turnId, String message) {
        super(message);
        this.code = code;
        this.turnId = turnId;
    }

    public String getCode() {
        return code;
    }

    public UUID getTurnId() {
        return turnId;
    }
}
