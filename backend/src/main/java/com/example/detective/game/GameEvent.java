package com.example.detective.game;

import java.util.Map;

public record GameEvent(String command, String characterKey, String message, Map<String, Object> payload) {
    public GameEvent {
        payload = payload == null ? Map.of() : Map.copyOf(payload);
    }

    public static GameEvent command(String command, String characterKey, String message) {
        return new GameEvent(command, characterKey, message, Map.of());
    }
}
