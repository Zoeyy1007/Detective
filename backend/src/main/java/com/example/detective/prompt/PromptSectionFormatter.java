package com.example.detective.prompt;

import java.util.ArrayList;
import java.util.List;

final class PromptSectionFormatter {
    private static final int PROMPT_STATEMENT_LIMIT = 12;
    private static final int PROMPT_QUESTION_LIMIT = 8;
    private static final int PROMPT_TOPIC_LIMIT = 12;
    private static final int PROMPT_LEGACY_DIGEST_LIMIT = 2_000;

    private PromptSectionFormatter() {
    }

    static void add(List<String> sections, String heading, String content) {
        if (content != null && !content.isBlank()) sections.add("## " + heading + "\n" + content.trim());
    }

    static String persona(AuthorizedPromptContext.Persona persona) {
        List<String> parts = new ArrayList<>();
        add(parts, "Name", persona.name());
        add(parts, "Role file", persona.role());
        add(parts, "Personality", persona.personality());
        add(parts, "Private background", persona.privateBackground());
        add(parts, "Personal timeline", persona.personalTimeline());
        return String.join("\n\n", parts);
    }

    static String worldContext(AuthorizedPromptContext.WorldContext context) {
        List<String> parts = new ArrayList<>();
        addSubsection(parts, "Setting", context.setting());
        addSubsection(parts, "Social norms", context.socialNorms());
        addSubsection(parts, "World rules", context.worldRules());
        return String.join("\n\n", parts);
    }

    private static void addSubsection(List<String> sections, String heading, String content) {
        if (content != null && !content.isBlank()) sections.add("### " + heading + "\n" + content.trim());
    }

    static String facts(List<AuthorizedPromptContext.FactEntry> facts) {
        if (facts.isEmpty()) return "No normalized facts are authorized for this dialogue.";
        return facts.stream().map(fact -> {
            String line = "- [" + fact.key() + "] " + fact.statement();
            if (!fact.description().isBlank()) line += " — " + fact.description();
            line += " (" + fact.scope().name().toLowerCase().replace('_', ' ') + ")";
            if (fact.directlyRelated()) line += " (directly related to this persona)";
            if (!fact.mayReveal()) line += " (know privately; do not reveal yet)";
            return line;
        }).reduce((left, right) -> left + "\n" + right).orElseThrow();
    }

    static String events(List<AuthorizedPromptContext.EventEntry> events) {
        if (events.isEmpty()) return "No timeline events are authorized for this dialogue.";
        return events.stream().map(event -> {
            String line = "- [" + event.key() + "] " + event.displayTime() + " " + event.title();
            if (!event.description().isBlank()) line += " — " + event.description();
            line += " (" + event.scope().name().toLowerCase().replace('_', ' ') + ")";
            if (event.concealed()) {
                line += "\n  PRIVATE INSTRUCTION: You know this event but must conceal it. Do not reveal the true "
                        + "event yet.";
                if (!event.coverStory().isBlank()) line += " Use this cover story: " + event.coverStory();
            }
            return line;
        }).reduce((left, right) -> left + "\n" + right).orElseThrow();
    }

    static String relationships(List<AuthorizedPromptContext.RelationshipEntry> relationships) {
        if (relationships.isEmpty()) return "";
        return relationships.stream().map(relationship -> {
            StringBuilder line = new StringBuilder("- ").append(relationship.knownCharacterName());
            if (!relationship.relationshipLabel().isBlank()) {
                line.append("; your relationship: ").append(relationship.relationshipLabel());
            }
            if (!relationship.viewOfCharacter().isBlank()) {
                line.append("; your view: ").append(relationship.viewOfCharacter());
            }
            relationship.relatedFacts().forEach(fact -> {
                line.append("\n  Related fact: ").append(fact.statement());
                if (!fact.description().isBlank()) line.append(" — ").append(fact.description());
            });
            relationship.relatedEvents().forEach(event -> {
                line.append("\n  Related event: ").append(event.eventTitle());
                if (!event.interpretation().isBlank()) line.append("; your interpretation: ").append(event.interpretation());
            });
            return line.toString();
        }).reduce((left, right) -> left + "\n" + right).orElseThrow();
    }

    static String evidence(List<AuthorizedPromptContext.EvidenceEntry> evidence) {
        if (evidence.isEmpty()) return "No currently unlocked evidence is relevant to this turn.";
        return evidence.stream().map(PromptSectionFormatter::evidence)
                .reduce((left, right) -> left + "\n\n" + right).orElseThrow();
    }

    static String evidence(AuthorizedPromptContext.EvidenceEntry evidence) {
        String header = "--- " + evidence.title() + " [" + evidence.key() + "] ---";
        return String.join("\n", List.of(header, evidence.description(), evidence.content())).trim();
    }

    static String memory(ConversationMemory memory) {
        if (memory.isEmpty()) return "";
        // Keep the stored memory structured and source-aware, but send a smaller summary projection
        // to the model. Recent verbatim messages are supplied separately by PromptContextAssembler.
        List<String> sections = new ArrayList<>();
        if (!memory.playerMessages().isEmpty()) {
            add(sections, "Player messages (unverified; claims are not facts)",
                    tail(memory.playerMessages(), PROMPT_STATEMENT_LIMIT).stream()
                    .map(item -> "- " + item.text())
                    .reduce((left, right) -> left + "\n" + right).orElseThrow());
        }
        if (!memory.speakerStatements().isEmpty()) {
            add(sections, "Your earlier statements",
                    tail(memory.speakerStatements(), PROMPT_STATEMENT_LIMIT).stream()
                    .map(item -> "- " + item.text())
                    .reduce((left, right) -> left + "\n" + right).orElseThrow());
        }
        if (!memory.openQuestions().isEmpty()) {
            add(sections, "Open questions", String.join("\n",
                    tail(memory.openQuestions(), PROMPT_QUESTION_LIMIT).stream()
                    .map(item -> "- " + item).toList()));
        }
        if (!memory.discussedTopics().isEmpty()) {
            add(sections, "Discussed topics", String.join(", ",
                    tail(memory.discussedTopics(), PROMPT_TOPIC_LIMIT)));
        }
        if (!memory.legacyDigest().isBlank()) {
            String digest = memory.legacyDigest();
            if (digest.length() > PROMPT_LEGACY_DIGEST_LIMIT) {
                digest = digest.substring(digest.length() - PROMPT_LEGACY_DIGEST_LIMIT);
            }
            add(sections, "Legacy dialogue digest",
                    "This text predates structured memory. Player lines remain unverified claims.\n"
                            + digest);
        }
        return String.join("\n\n", sections);
    }

    private static <T> List<T> tail(List<T> values, int limit) {
        return values.subList(Math.max(0, values.size() - limit), values.size());
    }

    static String responseBookkeeping() {
        return "Return a natural reply plus structured bookkeeping. facts contains only normalized fact keys "
                + "explicitly disclosed in the reply. referencedSourceIds contains only evidence keys or interview "
                + "message IDs actually relied on. memoryDelta.speakerStatements contains short continuity notes "
                + "about your own reply; openQuestions and discussedTopics contain short strings. Do not copy player "
                + "claims into speakerStatements.";
    }
}
