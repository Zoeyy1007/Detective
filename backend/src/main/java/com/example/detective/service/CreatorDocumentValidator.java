package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.model.EvidenceCategory;
import com.example.detective.model.EvidenceDiscoveryConfiguration.UnlockMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CreatorDocumentValidator {
    private static final Set<String> ACTION_TYPES = Set.of(
            "UNLOCK_EVIDENCE", "DISCOVER_FACT", "TRIGGER_EVENT", "SET_STATE", "MARK_SOLVED", "UNLOCK_ARCHIVE"
    );
    private static final Set<String> CHARACTER_TYPES = Set.of("WITNESS", "SUSPECT", "VICTIM", "OTHER");
    private static final Set<String> REVEAL_CONDITION_TYPES = Set.of(
            "ALWAYS", "EVIDENCE_PRESENTED", "EVIDENCE_DISCOVERED", "FACT_DISCOVERED", "MESSAGE_CONTAINS_ANY"
    );

    private final ConditionEvaluator conditionEvaluator;

    public CreatorDocumentValidator(ConditionEvaluator conditionEvaluator) {
        this.conditionEvaluator = conditionEvaluator;
    }

    void validateDocument(
            VersionInput version,
            List<CharacterInput> characters,
            List<FactInput> facts,
            List<EvidenceInput> evidence,
            List<TimelineInput> timeline,
            List<EventInput> events,
            List<RelationshipInput> relationships,
            List<RuleInput> rules,
            boolean publishing
    ) {
        Set<String> characterKeys = uniqueKeys(characters.stream().map(CharacterInput::key).toList(), "character");
        Set<String> factKeys = uniqueKeys(facts.stream().map(FactInput::key).toList(), "fact");
        Set<String> evidenceKeys = uniqueKeys(evidence.stream().map(EvidenceInput::key).toList(), "evidence");
        List<String> combinedEventKeys = new ArrayList<>(timeline.stream().map(TimelineInput::key).toList());
        combinedEventKeys.addAll(events.stream().map(EventInput::key).toList());
        Set<String> eventKeys = uniqueKeys(combinedEventKeys, "event");
        uniqueKeys(rules.stream().map(RuleInput::key).toList(), "rule");
        long victimCount = characters.stream()
                .filter(item -> "VICTIM".equals(normalizedCharacterType(item.type())))
                .count();
        if (victimCount > 1) throw invalid("Each story can have at most one victim character.");
        characters.forEach(item -> {
            required(item.name(), "Character name");
            String type = normalizedCharacterType(item.type());
            if (!CHARACTER_TYPES.contains(type)) {
                throw invalid("Character " + item.key() + " has unsupported type " + type + ".");
            }
            if ("OTHER".equals(type)) required(item.relationshipLabel(), "Specific relationship for " + item.name());
            if (item.dialogueAvailable() == null) {
                throw invalid("Choose dialogue availability for " + item.name() + ".");
            }
            requireReferences(item.knownFactKeys(), factKeys, "character " + item.key() + " known fact");
            requireReferences(item.revealableFactKeys(), factKeys, "character " + item.key() + " revealable fact");
            Map<String, Map<String, Object>> revealConditions = factRevealConditions(item.factRevealConditions());
            requireReferences(new ArrayList<>(revealConditions.keySet()), factKeys,
                    "character " + item.key() + " fact reveal condition");
            Set<String> revealable = new HashSet<>(safe(item.revealableFactKeys()));
            revealConditions.forEach((factKey, condition) -> {
                if (!revealable.contains(factKey)) {
                    throw invalid("Character " + item.key() + " has a reveal condition for non-revealable fact "
                            + factKey + ".");
                }
                validateRevealCondition(
                        condition, "fact " + factKey + " for character " + item.key(), evidenceKeys, factKeys
                );
            });
            String priorStatementKey = text(item.priorStatementEvidenceKey());
            if (!priorStatementKey.isBlank() && !evidenceKeys.contains(priorStatementKey)) {
                throw invalid("Character " + item.key() + " references unknown prior-statement evidence "
                        + priorStatementKey);
            }
        });
        facts.forEach(item -> {
            required(item.title(), "Fact title");
            requireReferences(item.relatedCharacterKeys(), characterKeys, "fact " + item.key() + " related character");
        });
        evidence.forEach(item -> {
            required(item.title(), "Evidence title");
            requireReferences(item.relatedFactKeys(), factKeys, "evidence " + item.key() + " related fact");
            requireReferences(item.relatedCharacterKeys(), characterKeys,
                    "evidence " + item.key() + " related character");
            validateEvidenceDiscovery(item, characterKeys, factKeys, eventKeys, publishing);
        });
        LocalDate timelineStartDate = parseDate(version.timelineStartDate());
        if (!timeline.isEmpty() && timelineStartDate == null) {
            throw invalid("Choose a timeline start day before adding timeline events.");
        }
        timeline.forEach(item -> {
            required(item.title(), "Timeline title");
            if (safe(item.characterKeys()).isEmpty()) {
                throw invalid("Timeline event " + item.key() + " must include at least one person.");
            }
            requireReferences(item.characterKeys(), characterKeys, "timeline event " + item.key() + " person");
            Instant start = parseInstant(item.occurredAt());
            Instant end = parseInstant(item.endAt());
            if (start == null || end == null) {
                throw invalid("Timeline event " + item.key() + " requires a start and end time.");
            }
            if (Duration.between(start, end).toSeconds() < 60) {
                throw invalid("Timeline event " + item.key() + " must last at least one minute.");
            }
            validateEventKnowledge(
                    "timeline event " + item.key(), item.knowledge(), characterKeys, evidenceKeys, factKeys
            );
        });
        events.forEach(item -> {
            required(item.title(), "Event title");
            parseEventDate(item.date());
            parseEventTime(item.time());
            if (safe(item.characterKeys()).isEmpty()) {
                throw invalid("Event " + item.key() + " must include at least one related character.");
            }
            requireReferences(item.characterKeys(), characterKeys, "event " + item.key() + " related character");
            validateEventKnowledge("event " + item.key(), item.knowledge(), characterKeys, evidenceKeys, factKeys);
        });
        Map<String, Set<String>> knownEventsByCharacter = new HashMap<>();
        timeline.forEach(item -> recordKnownEvent(item.key(), item.publiclyKnown(), item.knowledge(),
                characterKeys, knownEventsByCharacter));
        events.forEach(item -> recordKnownEvent(item.key(), item.publiclyKnown(), item.knowledge(),
                characterKeys, knownEventsByCharacter));
        Map<String, Set<String>> knownFactsByCharacter = new HashMap<>();
        Set<String> publicFactKeys = facts.stream().filter(FactInput::publiclyKnown)
                .map(FactInput::key).collect(Collectors.toSet());
        characters.forEach(item -> {
            Set<String> knownFacts = knownFactsByCharacter.computeIfAbsent(item.key(), ignored -> new HashSet<>());
            knownFacts.addAll(publicFactKeys);
            knownFacts.addAll(safe(item.knownFactKeys()));
            knownFacts.addAll(safe(item.revealableFactKeys()));
        });
        Set<String> relationshipPairs = new HashSet<>();
        relationships.forEach(item -> {
            String knower = required(item.knowerCharacterKey(), "Relationship knower");
            String known = required(item.knownCharacterKey(), "Relationship known character");
            requireReferences(List.of(knower, known), characterKeys, "relationship character");
            if (knower.equals(known)) throw invalid("A character cannot have a relationship with themselves.");
            if (!relationshipPairs.add(knower + "\u0000" + known)) {
                throw invalid("Duplicate relationship from " + knower + " to " + known + ".");
            }
            Set<String> linkedFacts = new HashSet<>();
            for (String factKey : safe(item.relatedFactKeys())) {
                String requiredFactKey = required(factKey, "Relationship fact");
                if (!factKeys.contains(requiredFactKey)) throw invalid("Unknown relationship fact: " + requiredFactKey);
                if (!linkedFacts.add(requiredFactKey)) throw invalid("Duplicate relationship fact: " + requiredFactKey);
                if (!knownFactsByCharacter.getOrDefault(knower, Set.of()).contains(requiredFactKey)) {
                    throw invalid("Character " + knower + " does not know relationship fact " + requiredFactKey + ".");
                }
            }
            rejectNullEntries(item.relatedEvents(), "Relationship events");
            Set<String> linkedEvents = new HashSet<>();
            for (RelationshipEventInput link : safe(item.relatedEvents())) {
                String eventKey = required(link.eventKey(), "Relationship event");
                if (!eventKeys.contains(eventKey)) throw invalid("Unknown relationship event: " + eventKey);
                if (!linkedEvents.add(eventKey)) throw invalid("Duplicate relationship event: " + eventKey);
                if (!knownEventsByCharacter.getOrDefault(knower, Set.of()).contains(eventKey)) {
                    throw invalid("Character " + knower + " does not know relationship event " + eventKey + ".");
                }
            }
        });
        rules.forEach(rule -> {
            required(rule.name(), "Rule name");
            if (rule.condition() == null || !conditionEvaluator.isSupported(rule.condition())) {
                throw invalid("Rule " + rule.key() + " has an unsupported condition tree.");
            }
            validateConditionReferences(rule.key(), rule.condition(), characterKeys, factKeys, evidenceKeys);
            for (ActionInput action : safe(rule.actions())) {
                String type = text(action.actionType()).toUpperCase(Locale.ROOT);
                if (!ACTION_TYPES.contains(type)) throw invalid("Rule " + rule.key() + " has unsupported action " + type);
                if ("UNLOCK_EVIDENCE".equals(type) && !evidenceKeys.contains(action.targetKey())) {
                    throw invalid("Rule " + rule.key() + " targets unknown evidence " + action.targetKey());
                }
                if ("DISCOVER_FACT".equals(type) && !factKeys.contains(action.targetKey())) {
                    throw invalid("Rule " + rule.key() + " targets unknown fact " + action.targetKey());
                }
            }
        });
        if (publishing && characters.isEmpty()) {
            throw invalid("A story needs at least one character before publishing.");
        }
    }

    private void validateConditionReferences(
            String ruleKey, Map<String, Object> condition, Set<String> characterKeys,
            Set<String> factKeys, Set<String> evidenceKeys
    ) {
        String type = String.valueOf(condition.getOrDefault("type", "")).toUpperCase(Locale.ROOT);
        if ("CHARACTER_OPENED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("characterKey", ""));
            if (!key.isBlank() && !characterKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown character " + key);
            }
        }
        if ("FACT_DISCOVERED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("factKey", condition.getOrDefault("key", "")));
            if (!key.isBlank() && !factKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown fact " + key);
            }
        }
        if ("EVIDENCE_DISCOVERED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("evidenceKey", condition.getOrDefault("key", "")));
            if (!key.isBlank() && !evidenceKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown evidence " + key);
            }
        }
        Object children = condition.get("conditions");
        if (children instanceof List<?> values) {
            values.stream().filter(Map.class::isInstance).forEach(value -> validateConditionReferences(
                    ruleKey, stringMap((Map<?, ?>) value), characterKeys, factKeys, evidenceKeys
            ));
        }
        Object child = condition.get("condition");
        if (child instanceof Map<?, ?> value) {
            validateConditionReferences(ruleKey, stringMap(value), characterKeys, factKeys, evidenceKeys);
        }
    }

    private void validateEvidenceDiscovery(
            EvidenceInput evidence, Set<String> characters, Set<String> facts, Set<String> events,
            boolean publishing
    ) {
        String label = "Evidence " + evidence.key();
        if (evidence.category() == null) throw invalid(label + " requires a category.");
        var testimony = evidence.testimony();
        var search = evidence.recordSearch();
        if (evidence.initialVisible()) {
            if (testimony != null || search != null) {
                throw invalid(label + " is initially visible and cannot have discovery configuration.");
            }
            return;
        }
        if (evidence.category() == EvidenceCategory.TESTIMONY) {
            if (search != null) throw invalid(label + " is testimony and cannot have record search metadata.");
            if (testimony == null) {
                if (publishing) throw invalid(label + " requires testimony discovery configuration before publishing.");
                return;
            }
            String character = required(testimony.characterKey(), label + " testimony character");
            requireReferences(List.of(character), characters, label + " testimony character");
            if (testimony.unlockMode() == null) throw invalid(label + " requires a testimony unlock mode.");
            var condition = testimony.disclosureCondition();
            if (testimony.unlockMode() == UnlockMode.FIRST_SUBSTANTIVE_REPLY) {
                if (condition != null) throw invalid(label + " first reply mode cannot have a disclosure condition.");
                return;
            }
            if (condition == null || condition.type() == null) {
                throw invalid(label + " requires an ANY or ALL disclosure condition.");
            }
            validateDiscoveryStrings(condition.factKeys(), label + " disclosure facts", 160);
            validateDiscoveryStrings(condition.eventKeys(), label + " disclosure events", 160);
            if (safe(condition.factKeys()).isEmpty() && safe(condition.eventKeys()).isEmpty()) {
                throw invalid(label + " requires at least one disclosed fact or event.");
            }
            requireReferences(condition.factKeys(), facts, label + " disclosure fact");
            requireReferences(condition.eventKeys(), events, label + " disclosure event");
        } else {
            if (testimony != null) throw invalid(label + " is a record and cannot have testimony configuration.");
            if (search == null) {
                if (publishing) throw invalid(label + " requires record search metadata before publishing.");
                return;
            }
            boundedDiscoveryText(search.system(), label + " search system", 80);
            boundedDiscoveryText(search.searchSynopsis(), label + " search synopsis", 1000);
            validateDiscoveryStrings(search.subjects(), label + " search subjects", 280);
            validateDiscoveryStrings(search.locations(), label + " search locations", 280);
            validateDiscoveryStrings(search.timeHints(), label + " search time hints", 280);
            validateDiscoveryStrings(search.aliases(), label + " search aliases", 280);
            if (safe(search.subjects()).isEmpty() && safe(search.locations()).isEmpty()
                    && safe(search.aliases()).isEmpty()) {
                throw invalid(label + " requires a search subject, location, or alias.");
            }
        }
    }

    private void boundedDiscoveryText(String value, String label, int limit) {
        required(value, label);
        if (value.length() > limit) throw invalid(label + " exceeds " + limit + " characters.");
    }

    private void validateDiscoveryStrings(List<String> values, String label, int itemLimit) {
        if (safe(values).size() > 50) throw invalid(label + " cannot contain more than 50 entries.");
        Set<String> seen = new HashSet<>();
        for (String value : safe(values)) {
            boundedDiscoveryText(value, label + " entry", itemLimit);
            if (!seen.add(value)) throw invalid(label + " contains duplicate entry " + value + ".");
        }
    }

    private Map<String, Object> stringMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private Set<String> uniqueKeys(List<String> values, String label) {
        Set<String> result = new HashSet<>();
        for (String value : values) {
            String key = required(value, capitalize(label) + " key");
            if (!result.add(key)) throw invalid("Duplicate " + label + " key: " + key);
        }
        return result;
    }

    List<FactInput> withGeneratedFactKeys(List<FactInput> facts) {
        return facts.stream().map(item -> text(item.key()).isBlank()
                ? new FactInput("fact-" + UUID.randomUUID(), item.title(), item.description(),
                        item.publiclyKnown(), item.relatedCharacterKeys())
                : item).toList();
    }

    String normalizedCharacterType(String value) {
        String type = text(value).toUpperCase(Locale.ROOT);
        return type.isBlank() ? "WITNESS" : type;
    }

    private void requireReferences(List<String> values, Set<String> allowed, String label) {
        for (String value : safe(values)) {
            if (!allowed.contains(value)) throw invalid("Unknown " + label + ": " + value);
        }
    }

    private void validateEventKnowledge(
            String eventLabel, List<EventKnowledgeInput> knowledge, Set<String> characterKeys,
            Set<String> evidenceKeys, Set<String> factKeys
    ) {
        Set<String> knownBy = new HashSet<>();
        for (EventKnowledgeInput item : safe(knowledge)) {
            String characterKey = required(item.characterKey(), "Known-by character for " + eventLabel);
            if (!characterKeys.contains(characterKey)) {
                throw invalid("Unknown " + eventLabel + " known-by character: " + characterKey);
            }
            if (!knownBy.add(characterKey)) {
                throw invalid("Duplicate known-by character " + characterKey + " for " + eventLabel + ".");
            }
            if (item.concealed()) {
                required(item.coverStory(), "Cover story for " + characterKey + " in " + eventLabel);
                validateRevealCondition(map(item.revealCondition()),
                        eventLabel + " concealment for " + characterKey, evidenceKeys, factKeys);
            }
        }
    }

    private void validateRevealCondition(
            Map<String, Object> condition, String label, Set<String> evidenceKeys, Set<String> factKeys
    ) {
        if (condition.isEmpty()) return;
        String type = String.valueOf(condition.getOrDefault("type", "")).toUpperCase(Locale.ROOT);
        if (!REVEAL_CONDITION_TYPES.contains(type) || !conditionEvaluator.isSupported(condition)) {
            throw invalid("Unsupported or incomplete reveal condition for " + label + ".");
        }
        if ("EVIDENCE_PRESENTED".equals(type) || "EVIDENCE_DISCOVERED".equals(type)) {
            String key = conditionReference(condition, "evidenceKey", "evidenceId", "key");
            if (!evidenceKeys.contains(key)) {
                throw invalid("Unknown evidence " + key + " in reveal condition for " + label + ".");
            }
        } else if ("FACT_DISCOVERED".equals(type)) {
            String key = conditionReference(condition, "factKey", "factId", "key");
            if (!factKeys.contains(key)) {
                throw invalid("Unknown fact " + key + " in reveal condition for " + label + ".");
            }
        } else if ("MESSAGE_CONTAINS_ANY".equals(type)) {
            Object keywords = condition.get("keywords");
            if (!(keywords instanceof List<?> values)
                    || values.stream().map(String::valueOf).noneMatch(value -> !value.isBlank())) {
                throw invalid("At least one keyword is required in reveal condition for " + label + ".");
            }
        }
    }

    private String conditionReference(Map<String, Object> condition, String... keys) {
        for (String key : keys) {
            Object value = condition.get(key);
            if (value != null && !String.valueOf(value).isBlank()) return String.valueOf(value).trim();
        }
        return "";
    }

    private void recordKnownEvent(
            String eventKey, boolean publiclyKnown, List<EventKnowledgeInput> knowledge,
            Set<String> characterKeys, Map<String, Set<String>> knownEventsByCharacter
    ) {
        if (publiclyKnown) characterKeys.forEach(key -> knownEventsByCharacter
                .computeIfAbsent(key, ignored -> new HashSet<>()).add(eventKey));
        safe(knowledge).forEach(item -> knownEventsByCharacter
                .computeIfAbsent(item.characterKey(), ignored -> new HashSet<>()).add(eventKey));
    }

    Map<String, Object> normalizeRevealCondition(Map<String, Object> condition) {
        if (condition.isEmpty()) return Map.of();
        Map<String, Object> normalized = new LinkedHashMap<>(condition);
        normalized.put("type", String.valueOf(condition.get("type")).trim().toUpperCase(Locale.ROOT));
        if (normalized.get("keywords") instanceof List<?> values) {
            normalized.put("keywords", values.stream().map(String::valueOf).map(String::trim)
                    .filter(value -> !value.isBlank()).distinct().toList());
        }
        return normalized;
    }

    Instant parseInstant(String value) {
        if (text(value).isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Timeline occurredAt must be an ISO-8601 instant: " + value);
        }
    }

    LocalDate parseDate(String value) {
        if (text(value).isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Timeline start day must be a valid date.");
        }
    }

    LocalDate parseEventDate(String value) {
        String date = required(value, "Event date");
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException exception) {
            throw invalid("Event date must be a valid ISO-8601 date.");
        }
    }

    LocalTime parseEventTime(String value) {
        if (text(value).isBlank()) return null;
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Event time must be a valid 24-hour time.");
        }
    }

    VersionInput emptyVersion() {
        return new VersionInput(null, null, null, null, null, null, null, null, null, null, null, null);
    }

    Map<String, Object> map(Map<String, Object> value) {
        return value == null ? Map.of() : value;
    }

    Map<String, Map<String, Object>> factRevealConditions(Map<String, Map<String, Object>> value) {
        return value == null ? Map.of() : value;
    }

    <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    void rejectNullEntries(List<?> values, String label) {
        if (values != null && values.stream().anyMatch(value -> value == null)) {
            throw invalid(label + " cannot contain null entries.");
        }
    }

    String required(String value, String label) {
        if (value == null || value.isBlank()) throw invalid(label + " is required.");
        return value.trim();
    }

    String text(String value) {
        return value == null ? "" : value.trim();
    }

    String blankToNull(String value) {
        return text(value).isBlank() ? null : value.trim();
    }

    private String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    InvalidCreatorDocumentException invalid(String message) {
        return new InvalidCreatorDocumentException(message);
    }
}
