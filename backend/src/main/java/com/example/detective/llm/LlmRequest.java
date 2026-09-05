package com.example.detective.llm;

import java.util.List;
import java.util.Map;

public record LlmRequest(
        String instructions,
        List<LlmMessage> input,
        int maxOutputTokens,
        String schemaName,
        Map<String, Object> outputSchema,
        String promptCacheKey,
        String safetyIdentifier,
        String reasoningEffort,
        String promptVersion,
        Map<String, String> metadata
) {
    public LlmRequest {
        input = List.copyOf(input);
        outputSchema = outputSchema == null ? Map.of() : Map.copyOf(outputSchema);
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
