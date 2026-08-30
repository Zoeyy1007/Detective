package com.example.detective.game;

import com.example.detective.model.GameSession;
import java.util.Set;

public record GameState(
        GameSession session,
        Set<String> factKeys,
        Set<String> evidenceKeys,
        Set<String> eventTypes
) {
}
