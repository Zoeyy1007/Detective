package com.example.detective.prompt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ConversationMemory(
        int schemaVersion,
        List<SourcedStatement> playerMessages,
        List<SourcedStatement> speakerStatements,
        List<String> openQuestions,
        List<String> discussedTopics,
        String legacyDigest
) {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public ConversationMemory {
        playerMessages = List.copyOf(playerMessages);
        speakerStatements = List.copyOf(speakerStatements);
        openQuestions = List.copyOf(openQuestions);
        discussedTopics = List.copyOf(discussedTopics);
        legacyDigest = legacyDigest == null ? "" : legacyDigest;
    }

    public static ConversationMemory empty() {
        return new ConversationMemory(CURRENT_SCHEMA_VERSION, List.of(), List.of(), List.of(), List.of(), "");
    }

    public boolean isEmpty() {
        return playerMessages.isEmpty() && speakerStatements.isEmpty() && openQuestions.isEmpty()
                && discussedTopics.isEmpty() && legacyDigest.isBlank();
    }

    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "conversation-memory");
        result.put("schemaVersion", schemaVersion);
        result.put("playerMessages", playerMessages.stream().map(SourcedStatement::toMap).toList());
        result.put("speakerStatements", speakerStatements.stream().map(SourcedStatement::toMap).toList());
        result.put("openQuestions", openQuestions);
        result.put("discussedTopics", discussedTopics);
        if (!legacyDigest.isBlank()) result.put("legacyDigest", legacyDigest);
        return Map.copyOf(result);
    }

    public static ConversationMemory fromMap(Map<String, Object> value) {
        if (value == null || value.isEmpty()) return empty();
        int version = integer(value.get("schemaVersion"), CURRENT_SCHEMA_VERSION);
        String legacy = text(value.get("legacyDigest"));
        if (legacy.isBlank()) legacy = text(value.get("dialogueDigest"));
        return new ConversationMemory(
                version,
                statements(value.containsKey("playerMessages")
                        ? value.get("playerMessages")
                        : value.get("playerClaims")),
                statements(value.get("speakerStatements")),
                strings(value.get("openQuestions")),
                strings(value.get("discussedTopics")),
                legacy
        );
    }

    private static List<SourcedStatement> statements(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        List<SourcedStatement> result = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof Map<?, ?> map)) continue;
            String statement = text(map.get("text"));
            String sourceMessageId = text(map.get("sourceMessageId"));
            if (!statement.isBlank() && !sourceMessageId.isBlank()) {
                result.add(new SourcedStatement(statement, sourceMessageId));
            }
        }
        return List.copyOf(result);
    }

    private static List<String> strings(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        return values.stream().map(ConversationMemory::text).filter(item -> !item.isBlank()).toList();
    }

    private static int integer(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    public record SourcedStatement(String text, String sourceMessageId) {
        public SourcedStatement {
            text = text == null ? "" : text.trim();
            sourceMessageId = sourceMessageId == null ? "" : sourceMessageId.trim();
        }

        private Map<String, Object> toMap() {
            return Map.of("text", text, "sourceMessageId", sourceMessageId);
        }
    }
}
