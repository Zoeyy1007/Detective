package com.example.detective.game;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.example.detective.model.GameSession;
import com.example.detective.repository.SessionEventRepository;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GameEventRecorderTest {
    @Test
    void recordingAnAuditEventDoesNotAutomaticallyInvalidateDialogueContext() {
        SessionEventRepository events = mock(SessionEventRepository.class);
        GameSession session = mock(GameSession.class);

        new GameEventRecorder(events).record(session, "CHARACTER_OPENED", Map.of(), Instant.now());

        verify(session, never()).advanceContextRevision();
        verify(events).save(org.mockito.ArgumentMatchers.any());
    }
}
