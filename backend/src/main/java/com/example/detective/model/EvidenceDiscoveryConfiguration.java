package com.example.detective.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.List;
import tools.jackson.databind.annotation.JsonDeserialize;

public record EvidenceDiscoveryConfiguration(Testimony testimony, RecordSearch recordSearch) {
    public enum UnlockMode {
        FIRST_SUBSTANTIVE_REPLY,
        DISCLOSURE;

        @JsonCreator
        public static UnlockMode fromJson(Object value) {
            if (!(value instanceof String text)) throw new IllegalArgumentException("Unlock mode must be text.");
            return valueOf(text);
        }
    }

    public enum MatchMode {
        ANY,
        ALL;

        @JsonCreator
        public static MatchMode fromJson(Object value) {
            if (!(value instanceof String text)) throw new IllegalArgumentException("Disclosure matching mode must be text.");
            return valueOf(text);
        }
    }

    public record Testimony(UnlockMode unlockMode, DisclosureCondition disclosureCondition) {
    }

    public record DisclosureCondition(
            MatchMode type,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> factKeys,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> eventKeys
    ) {
        public DisclosureCondition {
            factKeys = factKeys == null ? List.of() : factKeys;
            eventKeys = eventKeys == null ? List.of() : eventKeys;
        }
    }

    public record RecordSearch(
            @JsonDeserialize(using = DiscoveryTextDeserializer.class) String system,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> subjects,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> locations,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> timeHints,
            @JsonDeserialize(contentUsing = DiscoveryTextDeserializer.class) List<String> aliases,
            @JsonDeserialize(using = DiscoveryTextDeserializer.class) String searchSynopsis
    ) {
        public RecordSearch {
            subjects = subjects == null ? List.of() : subjects;
            locations = locations == null ? List.of() : locations;
            timeHints = timeHints == null ? List.of() : timeHints;
            aliases = aliases == null ? List.of() : aliases;
        }
    }
}
