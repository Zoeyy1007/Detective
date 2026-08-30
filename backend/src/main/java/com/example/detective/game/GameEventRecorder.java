package com.example.detective.game;

import com.example.detective.model.GameSession;
import com.example.detective.model.SessionEvent;
import com.example.detective.repository.SessionEventRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class GameEventRecorder {
    private final SessionEventRepository repository;

    public GameEventRecorder(SessionEventRepository repository) {
        this.repository = repository;
    }

    public void record(GameSession session, String type, Map<String, Object> payload, Instant occurredAt) {
        String key = type.toLowerCase(Locale.ROOT).replace('_', '-') + "-" + UUID.randomUUID();
        repository.save(new SessionEvent(session, key, type, payload, occurredAt));
    }
}
