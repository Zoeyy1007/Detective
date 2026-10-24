package com.example.detective.service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AuthAttemptLimiter {
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String key, int maximum, Duration duration) {
        Instant now = Instant.now();
        Window result = windows.compute(key, (ignored, current) -> {
            if (current == null || !current.startedAt().plus(duration).isAfter(now)) {
                return new Window(now, 1);
            }
            return new Window(current.startedAt(), current.count() + 1);
        });
        if (result.count() > maximum) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before trying again.");
        }
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().startedAt()
                    .plus(Duration.ofHours(1)).isBefore(now));
        }
    }

    public void clear(String key) {
        windows.remove(key);
    }

    private record Window(Instant startedAt, int count) {
    }
}
