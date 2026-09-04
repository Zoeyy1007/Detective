package com.example.detective.game;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ConditionEvaluator {
    public boolean matches(Map<String, Object> condition, GameState state, GameEvent event) {
        String type = text(condition.get("type")).toUpperCase(Locale.ROOT);
        return switch (type) {
            case "ALWAYS" -> true;
            case "AND" -> children(condition).stream().allMatch(child -> matches(child, state, event));
            case "OR" -> children(condition).stream().anyMatch(child -> matches(child, state, event));
            case "NOT" -> !matches(child(condition), state, event);
            case "COMMAND_IS" -> equalsAny(event.command(), condition, "command", "value");
            case "CHARACTER_OPENED" -> "OPEN_CHARACTER".equals(event.command())
                    && equalsAny(event.characterKey(), condition, "characterKey", "characterId");
            case "MESSAGE_CONTAINS_ANY" -> containsKeywords(event, condition, false);
            case "MESSAGE_CONTAINS_ALL" -> containsKeywords(event, condition, true);
            case "FACT_DISCOVERED" -> containsAny(state.factKeys(), condition, "factKey", "factId", "key");
            case "EVIDENCE_DISCOVERED" -> containsAny(state.evidenceKeys(), condition, "evidenceKey", "evidenceId", "key");
            case "EVIDENCE_PRESENTED" -> containsAny(
                    payloadStrings(event, "presentedEvidence"), condition, "evidenceKey", "evidenceId", "key"
            );
            case "EVENT_OCCURRED" -> containsAny(state.eventTypes(), condition, "eventType", "value");
            case "GAME_STATUS" -> equalsAny(state.session().getStatus(), condition, "status", "value");
            case "STATE_EQUALS" -> Objects.equals(
                    state.session().getStateValue(text(condition.get("key"))),
                    condition.get("value")
            );
            default -> false;
        };
    }

    public boolean isSupported(Map<String, Object> condition) {
        if (condition == null) return false;
        String type = text(condition.get("type")).toUpperCase(Locale.ROOT);
        return switch (type) {
            case "ALWAYS" -> true;
            case "COMMAND_IS" -> hasAnyValue(condition, "command", "value");
            case "CHARACTER_OPENED" -> hasAnyValue(condition, "characterKey", "characterId");
            case "MESSAGE_CONTAINS_ANY", "MESSAGE_CONTAINS_ALL" -> hasKeywords(condition);
            case "FACT_DISCOVERED" -> hasAnyValue(condition, "factKey", "factId", "key");
            case "EVIDENCE_DISCOVERED", "EVIDENCE_PRESENTED" ->
                    hasAnyValue(condition, "evidenceKey", "evidenceId", "key");
            case "EVENT_OCCURRED" -> hasAnyValue(condition, "eventType", "value");
            case "GAME_STATUS" -> hasAnyValue(condition, "status", "value");
            case "STATE_EQUALS" -> !text(condition.get("key")).isBlank() && condition.containsKey("value");
            case "AND", "OR" -> hasSupportedChildren(condition);
            case "NOT" -> condition.get("condition") instanceof Map<?, ?> value
                    && isSupported(copy(value));
            default -> false;
        };
    }

    private boolean hasKeywords(Map<String, Object> condition) {
        Object raw = condition.get("keywords");
        return raw instanceof List<?> values
                && !values.isEmpty()
                && values.stream().map(this::text).allMatch(value -> !value.isBlank());
    }

    private boolean hasAnyValue(Map<String, Object> condition, String... keys) {
        for (String key : keys) {
            if (!text(condition.get(key)).isBlank()) return true;
        }
        return false;
    }

    private boolean hasSupportedChildren(Map<String, Object> condition) {
        Object raw = condition.get("conditions");
        if (!(raw instanceof List<?> values) || values.isEmpty()) return false;
        return values.stream().allMatch(value -> value instanceof Map<?, ?> map && isSupported(copy(map)));
    }

    private boolean containsKeywords(GameEvent event, Map<String, Object> condition, boolean requireAll) {
        if (!"PROCESS_MESSAGE".equals(event.command()) || event.message() == null) {
            return false;
        }
        Object raw = condition.get("keywords");
        if (!(raw instanceof List<?> values) || values.isEmpty()) {
            return false;
        }
        String message = event.message().toLowerCase(Locale.ROOT);
        var matches = values.stream()
                .map(this::text)
                .filter(value -> !value.isBlank())
                .map(value -> value.toLowerCase(Locale.ROOT))
                .map(message::contains)
                .toList();
        return !matches.isEmpty() && (requireAll ? matches.stream().allMatch(Boolean::booleanValue)
                : matches.stream().anyMatch(Boolean::booleanValue));
    }

    private boolean containsAny(Iterable<String> available, Map<String, Object> condition, String... keys) {
        for (String candidate : available) {
            if (equalsAny(candidate, condition, keys)) {
                return true;
            }
        }
        return false;
    }

    private List<String> payloadStrings(GameEvent event, String key) {
        Object value = event.payload().get(key);
        if (!(value instanceof List<?> values)) return List.of();
        return values.stream().map(this::text).filter(item -> !item.isBlank()).toList();
    }

    private boolean equalsAny(String actual, Map<String, Object> condition, String... keys) {
        if (actual == null) {
            return false;
        }
        for (String key : keys) {
            String expected = text(condition.get(key));
            if (!expected.isBlank() && actual.equalsIgnoreCase(expected)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> child(Map<String, Object> condition) {
        Object value = condition.get("condition");
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        return copy(map);
    }

    private List<Map<String, Object>> children(Map<String, Object> condition) {
        Object value = condition.get("conditions");
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).map(Map.class::cast).map(this::copy).toList();
    }

    private Map<String, Object> copy(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
