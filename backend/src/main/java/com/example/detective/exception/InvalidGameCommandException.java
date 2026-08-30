package com.example.detective.exception;

public class InvalidGameCommandException extends RuntimeException {
    public InvalidGameCommandException(String message) {
        super(message);
    }
}
