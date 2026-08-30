package com.example.detective.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GameStateResponse(
        UUID id,
        String storyId,
        UUID storyVersionId,
        int storyVersion,
        String status,
        boolean caseSolved,
        boolean archiveUnlocked,
        int unlockThreshold,
        int totalEvidence,
        List<String> unlockedEvidence,
        List<String> discoveredFacts,
        List<GameEventResponse> events,
        List<String> newlyUnlocked,
        Instant startedAt,
        Instant completedAt,
        Instant updatedAt
) {
}
