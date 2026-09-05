package com.example.detective.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DialogueTurnTest {
    @Test
    void expiresAndRetriesWithANewAttemptIdentity() {
        Instant started = Instant.parse("2026-09-04T12:00:00Z");
        UUID firstAttempt = UUID.randomUUID();
        DialogueTurn turn = turn(firstAttempt, started);

        assertThat(turn.isPending()).isTrue();
        assertThat(turn.isExpired(started.plusSeconds(119), Duration.ofSeconds(120))).isFalse();
        assertThat(turn.isExpired(started.plusSeconds(120), Duration.ofSeconds(120))).isTrue();

        UUID errorId = UUID.randomUUID();
        turn.fail("TURN_EXPIRED", "expired", errorId, started.plusSeconds(120));
        assertThat(turn.getFailureErrorId()).isEqualTo(errorId);
        UUID retryAttempt = UUID.randomUUID();
        turn.retry(8, List.of("record-2"), retryAttempt, started.plusSeconds(121));

        assertThat(turn.isPending()).isTrue();
        assertThat(turn.getAttemptCount()).isEqualTo(2);
        assertThat(turn.matchesAttempt(firstAttempt)).isFalse();
        assertThat(turn.matchesAttempt(retryAttempt)).isTrue();
        assertThat(turn.getRetrievedEvidenceKeys()).containsExactly("record-2");
        assertThat(turn.getFailureErrorId()).isNull();
    }

    @Test
    void completedTurnIsTerminal() {
        Instant now = Instant.now();
        DialogueTurn turn = turn(UUID.randomUUID(), now);
        turn.complete(mock(Message.class), false, 12, "resp_123", now);

        assertThat(turn.isCompleted()).isTrue();
        assertThat(turn.getProviderResponseId()).isEqualTo("resp_123");
        assertThatThrownBy(() -> turn.retry(2, List.of(), UUID.randomUUID(), now))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot retry");
    }

    private DialogueTurn turn(UUID attemptId, Instant startedAt) {
        return new DialogueTurn(
                mock(GameSession.class), mock(Conversation.class), mock(DetectiveCharacter.class),
                mock(Message.class), UUID.randomUUID(), 7, null, List.of("record-1"),
                attemptId, startedAt
        );
    }
}
