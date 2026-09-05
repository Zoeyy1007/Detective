package com.example.detective.llm;

import java.util.Map;

public record LlmResponse(
        String text,
        Map<String, Object> structuredOutput,
        String model,
        int promptTokens,
        int completionTokens,
        int totalTokens,
        int cachedInputTokens,
        int cacheWriteTokens,
        String responseId
) {
}
