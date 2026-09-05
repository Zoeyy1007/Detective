package com.example.detective.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GameSessionTest {
    @Test
    void solvedAndAbandonedSessionsAreTerminal() {
        GameSession solved = session();
        solved.markSolved(Instant.now());
        assertThat(solved.isSolved()).isTrue();
        assertThat(solved.abandon(Instant.now())).isFalse();

        GameSession abandoned = session();
        assertThat(abandoned.abandon(Instant.now())).isTrue();
        assertThatThrownBy(() -> abandoned.markSolved(Instant.now()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot solve");
    }

    private GameSession session() {
        return new GameSession(mock(StoryVersion.class), mock(UserAccount.class), UUID.randomUUID());
    }
}
