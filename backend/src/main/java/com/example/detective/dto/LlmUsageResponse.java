package com.example.detective.dto;

public record LlmUsageResponse(
        int promptTokens,
        int completionTokens,
        int totalTokens,
        int cacheHitTokens,
        int cacheMissTokens
) {
    public static LlmUsageResponse empty() {
        return new LlmUsageResponse(0, 0, 0, 0, 0);
    }
}
