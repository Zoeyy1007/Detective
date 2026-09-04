package com.example.detective.prompt;

import com.example.detective.exception.InvalidModelResponseException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DialogueResponseContract {
    private static final Set<String> INTENTS = Set.of(
            "ANSWER", "DISCLOSE", "DENY", "CLARIFY", "ANALYZE", "CONFESS"
    );
    private static final int REPLY_LIMIT = 12_000;
    private static final int ID_LIMIT = 200;
    private static final int MEMORY_ITEM_LIMIT = 500;

    private DialogueResponseContract() {
    }

    public static DialogueResponse parse(Map<String, Object> raw, String fallbackReply) {
        Map<String, Object> value = raw == null ? Map.of() : raw;
        String reply = boundedText(value.get("reply"), REPLY_LIMIT, "reply");
        if (reply.isBlank()) reply = boundedText(fallbackReply, REPLY_LIMIT, "reply");
        String intent = text(value.get("intent")).toUpperCase();
        if (!INTENTS.contains(intent)) intent = "ANSWER";
        return new DialogueResponse(
                reply,
                strings(value.get("facts"), 50, ID_LIMIT, "facts"),
                strings(value.get("referencedSourceIds"), 50, ID_LIMIT, "referencedSourceIds"),
                intent,
                MemoryDelta.from(value.get("memoryDelta"))
        );
    }

    public static Map<String, Object> schema() {
        Map<String, Object> idArray = Map.of(
                "type", "array", "maxItems", 50,
                "items", Map.of("type", "string", "maxLength", ID_LIMIT)
        );
        Map<String, Object> memoryArray = Map.of(
                "type", "array", "maxItems", 10,
                "items", Map.of("type", "string", "maxLength", MEMORY_ITEM_LIMIT)
        );
        Map<String, Object> memoryDelta = Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "speakerStatements", memoryArray,
                        "openQuestions", memoryArray,
                        "discussedTopics", memoryArray
                ),
                "required", List.of("speakerStatements", "openQuestions", "discussedTopics")
        );
        return Map.of(
                "type", "object",
                "additionalProperties", false,
                "properties", Map.of(
                        "reply", Map.of("type", "string", "maxLength", REPLY_LIMIT),
                        "facts", idArray,
                        "referencedSourceIds", idArray,
                        "intent", Map.of("type", "string", "enum", List.copyOf(INTENTS)),
                        "memoryDelta", memoryDelta
                ),
                "required", List.of("reply", "facts", "referencedSourceIds", "intent", "memoryDelta")
        );
    }

    private static List<String> strings(Object raw, int limit, int itemLimit, String field) {
        if (!(raw instanceof List<?> values)) return List.of();
        if (values.size() > limit) {
            throw new InvalidModelResponseException(
                    "Language-model response exceeded the " + field + " item limit."
            );
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (Object value : values) {
            String item = boundedText(value, itemLimit, field);
            if (!item.isBlank()) result.add(item);
        }
        return List.copyOf(result);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String boundedText(Object value, int limit, String field) {
        String result = text(value);
        if (result.length() > limit) {
            throw new InvalidModelResponseException(
                    "Language-model response exceeded the " + field + " length limit."
            );
        }
        return result;
    }

    public record DialogueResponse(
            String reply,
            List<String> facts,
            List<String> referencedSourceIds,
            String intent,
            MemoryDelta memoryDelta
    ) {
        public DialogueResponse {
            reply = text(reply);
            facts = List.copyOf(facts);
            referencedSourceIds = List.copyOf(referencedSourceIds);
            intent = text(intent);
            memoryDelta = memoryDelta == null ? MemoryDelta.empty() : memoryDelta;
        }

        public DialogueResponse validate(Set<String> allowedFactKeys, Set<String> allowedSourceIds) {
            List<String> rejectedFacts = facts.stream().filter(key -> !allowedFactKeys.contains(key)).toList();
            List<String> rejectedSources = referencedSourceIds.stream()
                    .filter(key -> !allowedSourceIds.contains(key)).toList();
            if (!rejectedFacts.isEmpty() || !rejectedSources.isEmpty()) {
                throw new InvalidModelResponseException(
                        "Language-model response referenced facts or sources outside the authorized context."
                );
            }
            return this;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("reply", reply);
            result.put("facts", facts);
            result.put("referencedSourceIds", referencedSourceIds);
            result.put("intent", intent);
            result.put("memoryDelta", memoryDelta.toMap());
            return Map.copyOf(result);
        }
    }

    public record MemoryDelta(
            List<String> speakerStatements,
            List<String> openQuestions,
            List<String> discussedTopics
    ) {
        public MemoryDelta {
            speakerStatements = List.copyOf(speakerStatements);
            openQuestions = List.copyOf(openQuestions);
            discussedTopics = List.copyOf(discussedTopics);
        }

        public static MemoryDelta empty() {
            return new MemoryDelta(List.of(), List.of(), List.of());
        }

        static MemoryDelta from(Object raw) {
            if (!(raw instanceof Map<?, ?> map)) return empty();
            return new MemoryDelta(
                    strings(map.get("speakerStatements"), 10, MEMORY_ITEM_LIMIT, "memoryDelta.speakerStatements"),
                    strings(map.get("openQuestions"), 10, MEMORY_ITEM_LIMIT, "memoryDelta.openQuestions"),
                    strings(map.get("discussedTopics"), 10, MEMORY_ITEM_LIMIT, "memoryDelta.discussedTopics")
            );
        }

        Map<String, Object> toMap() {
            return Map.of(
                    "speakerStatements", speakerStatements,
                    "openQuestions", openQuestions,
                    "discussedTopics", discussedTopics
            );
        }
    }
}
