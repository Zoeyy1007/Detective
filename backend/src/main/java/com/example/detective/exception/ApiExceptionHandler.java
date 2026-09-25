package com.example.detective.exception;

import com.example.detective.dto.ApiErrorResponse;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response(
                HttpStatus.NOT_FOUND, exception.getMessage(), null, null, null
        ));
    }

    @ExceptionHandler({
            InvalidGameCommandException.class,
            InvalidCreatorDocumentException.class,
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class
    })
    ResponseEntity<ApiErrorResponse> handleBadRequest(Exception exception) {
        String message = exception instanceof MethodArgumentNotValidException validationException
                ? validationException.getBindingResult().getFieldErrors().stream()
                        .findFirst()
                        .map(error -> error.getField() + " " + error.getDefaultMessage())
                        .orElse("Request validation failed.")
                : exception instanceof HttpMessageNotReadableException
                        ? "The request body is malformed or contains an invalid value."
                        : exception.getMessage();
        return ResponseEntity.badRequest().body(response(
                HttpStatus.BAD_REQUEST, message, "INVALID_REQUEST", null, null
        ));
    }

    @ExceptionHandler(LlmProviderException.class)
    ResponseEntity<ApiErrorResponse> handleProvider(LlmProviderException exception) {
        DialogueFailure failure = DialogueFailure.from(exception);
        LOGGER.error("llm_request_failed errorId={} code={}", failure.errorId(), failure.code(), exception);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(response(
                HttpStatus.BAD_GATEWAY, failure.publicMessage(), failure.code(), null, failure.errorId()
        ));
    }

    @ExceptionHandler(DialogueTurnConflictException.class)
    ResponseEntity<ApiErrorResponse> handleTurnConflict(DialogueTurnConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response(
                HttpStatus.CONFLICT, exception.getMessage(), exception.getCode(), exception.getTurnId(), null
        ));
    }

    @ExceptionHandler(DialogueCompletionException.class)
    ResponseEntity<ApiErrorResponse> handleDialogueCompletion(DialogueCompletionException exception) {
        LOGGER.error("dialogue_completion_failed errorId={}", exception.getErrorId(), exception.getCause());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                exception.getMessage(),
                "COMPLETION_ERROR",
                null,
                exception.getErrorId()
        ));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiErrorResponse> handleDataConflict(DataIntegrityViolationException exception) {
        UUID errorId = UUID.randomUUID();
        LOGGER.error("data_integrity_violation errorId={}", errorId, exception);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response(
                HttpStatus.CONFLICT,
                "The request conflicts with data that was already stored.",
                "DATA_CONFLICT",
                null,
                errorId
        ));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiErrorResponse> handleResponseStatus(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        String message = exception.getReason() == null ? status.getReasonPhrase() : exception.getReason();
        return ResponseEntity.status(status).body(response(status, message, null, null, null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiErrorResponse> handleUnexpected(Exception exception) {
        UUID errorId = UUID.randomUUID();
        LOGGER.error("unhandled_api_error errorId={}", errorId, exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "The server could not complete the request.",
                "INTERNAL_ERROR",
                null,
                errorId
        ));
    }

    private ApiErrorResponse response(
            HttpStatus status, String message, String code, UUID turnId, UUID errorId
    ) {
        return new ApiErrorResponse(
                Instant.now(), status.value(), status.getReasonPhrase(), message, code, turnId, errorId
        );
    }
}
