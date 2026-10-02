package com.example.detective.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void providerFailuresUseStablePublicCodeMessageAndCorrelationId() {
        LlmProviderException failure = new LlmProviderException("secret provider detail");

        var response = handler.handleProvider(failure);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().code()).isEqualTo("LLM_PROVIDER_ERROR");
        assertThat(response.getBody().message())
                .isEqualTo("The language-model provider could not complete the request.")
                .doesNotContain("secret");
        assertThat(response.getBody().errorId()).isEqualTo(failure.getErrorId());
    }

    @Test
    void invalidModelOutputUsesItsOwnStableFailureCode() {
        var response = handler.handleProvider(new InvalidModelResponseException("parser detail"));

        assertThat(response.getBody().code()).isEqualTo("MODEL_OUTPUT_INVALID");
        assertThat(response.getBody().message())
                .isEqualTo("The language-model response could not be validated.");
        assertThat(response.getBody().errorId()).isNotNull();
    }

    @Test
    void invalidCreatorDocumentsReturnBadRequest() {
        var response = handler.handleBadRequest(
                new InvalidCreatorDocumentException("Relationships cannot contain null entries.")
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo("INVALID_REQUEST");
    }

    @Test
    void persistenceAndUnexpectedFailuresDoNotExposeInternalMessages() {
        var conflict = handler.handleDataConflict(new DataIntegrityViolationException("constraint_name"));
        var unexpected = handler.handleUnexpected(new IllegalStateException("database password"));

        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().code()).isEqualTo("DATA_CONFLICT");
        assertThat(conflict.getBody().message()).doesNotContain("constraint_name");
        assertThat(unexpected.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(unexpected.getBody().code()).isEqualTo("INTERNAL_ERROR");
        assertThat(unexpected.getBody().message()).doesNotContain("password");
    }

    @Test
    void dialogueCompletionUsesThePersistedCorrelationId() {
        java.util.UUID errorId = java.util.UUID.randomUUID();

        var response = handler.handleDialogueCompletion(new DialogueCompletionException(
                errorId, new IllegalStateException("internal detail")
        ));

        assertThat(response.getBody().code()).isEqualTo("COMPLETION_ERROR");
        assertThat(response.getBody().errorId()).isEqualTo(errorId);
        assertThat(response.getBody().message()).doesNotContain("internal detail");
    }
}
