package com.example.detective.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DialogueTurnAttemptTest {
    @Test
    void capturesAttemptIdentityAndRetainsFailureCorrelation() {
        DialogueTurn turn = mock(DialogueTurn.class);
        UUID attemptId = UUID.randomUUID();
        UUID errorId = UUID.randomUUID();
        Instant started = Instant.parse("2026-09-04T12:00:00Z");
        when(turn.getCurrentAttemptId()).thenReturn(attemptId);
        when(turn.getAttemptCount()).thenReturn(2);
        when(turn.getExpectedContextRevision()).thenReturn(9L);
        when(turn.getProcessingStartedAt()).thenReturn(started);
        DialogueTurnAttempt attempt = new DialogueTurnAttempt(turn);

        attempt.fail("LLM_PROVIDER_ERROR", "Provider unavailable.", errorId, started.plusSeconds(1));

        assertThat(attempt.getAttemptId()).isEqualTo(attemptId);
        assertThat(attempt.getAttemptNumber()).isEqualTo(2);
        assertThat(attempt.getExpectedContextRevision()).isEqualTo(9);
        assertThat(attempt.getStatus()).isEqualTo(DialogueTurnStatus.FAILED);
        assertThat(attempt.getFailureErrorId()).isEqualTo(errorId);
    }

    @Test
    void storesSuccessfulServerTimings() {
        DialogueTurn turn = mock(DialogueTurn.class);
        Instant started = Instant.parse("2026-09-04T12:00:00Z");
        when(turn.getCurrentAttemptId()).thenReturn(UUID.randomUUID());
        when(turn.getAttemptCount()).thenReturn(1);
        when(turn.getExpectedContextRevision()).thenReturn(0L);
        when(turn.getProcessingStartedAt()).thenReturn(started);
        DialogueTurnAttempt attempt = new DialogueTurnAttempt(turn);

        attempt.complete("response-1", 125.5, 8.25, started.plusSeconds(1));

        assertThat(attempt.getStatus()).isEqualTo(DialogueTurnStatus.COMPLETED);
        assertThat(attempt.getProviderMs()).isEqualTo(125.5);
        assertThat(attempt.getRetrievalMs()).isEqualTo(8.25);
    }
}
