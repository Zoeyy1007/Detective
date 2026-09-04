package com.example.detective.exception;

public class InvalidModelResponseException extends LlmProviderException {
    public InvalidModelResponseException(String message) {
        super(message);
    }
}
