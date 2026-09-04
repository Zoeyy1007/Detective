package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.exception.InvalidModelResponseException;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DialogueResponseContractTest {
    @Test
    void parsesAndValidatesModelBookkeepingAgainstAuthorizedIds() {
        DialogueResponseContract.DialogueResponse response = DialogueResponseContract.parse(Map.of(
                "reply", "The access log contradicts that account.",
                "facts", List.of("known-fact"),
                "referencedSourceIds", List.of("access-log"),
                "intent", "analyze",
                "memoryDelta", Map.of(
                        "speakerStatements", List.of("I identified a contradiction."),
                        "openQuestions", List.of("Who used the terminal?"),
                        "discussedTopics", List.of("access log")
                )
        ), "fallback").validate(Set.of("known-fact"), Set.of("access-log"));

        assertThat(response.reply()).isEqualTo("The access log contradicts that account.");
        assertThat(response.facts()).containsExactly("known-fact");
        assertThat(response.referencedSourceIds()).containsExactly("access-log");
        assertThat(response.intent()).isEqualTo("ANALYZE");
        assertThat(response.memoryDelta().speakerStatements())
                .containsExactly("I identified a contradiction.");
    }

    @Test
    void rejectsBookkeepingOutsideTheAuthorizedContext() {
        DialogueResponseContract.DialogueResponse response = DialogueResponseContract.parse(Map.of(
                "reply", "I relied on a sealed record.",
                "facts", List.of("hidden-fact"),
                "referencedSourceIds", List.of("locked-record"),
                "intent", "ANSWER",
                "memoryDelta", Map.of(
                        "speakerStatements", List.of(),
                        "openQuestions", List.of(),
                        "discussedTopics", List.of()
                )
        ), "fallback");

        assertThatThrownBy(() -> response.validate(Set.of("known-fact"), Set.of("access-log")))
                .isInstanceOf(InvalidModelResponseException.class)
                .hasMessageContaining("outside the authorized context");
    }

    @Test
    void rejectsOversizedMemoryItemsBeforeTheyCanBePersistedAndReused() {
        String oversized = "x".repeat(800);
        assertThatThrownBy(() -> DialogueResponseContract.parse(Map.of(
                    "reply", "Answer",
                    "facts", List.of(),
                    "referencedSourceIds", List.of(),
                    "intent", "ANSWER",
                    "memoryDelta", Map.of(
                            "speakerStatements", List.of(oversized),
                            "openQuestions", List.of(),
                            "discussedTopics", List.of()
                    )
                ), "fallback"))
                .isInstanceOf(InvalidModelResponseException.class)
                .hasMessageContaining("memoryDelta.speakerStatements length limit");
    }

    @Test
    void suppliesSafeDefaultsForLegacyOrIncompleteOutput() {
        DialogueResponseContract.DialogueResponse response = DialogueResponseContract.parse(
                Map.of("facts", List.of("fact")), "Fallback reply"
        );

        assertThat(response.reply()).isEqualTo("Fallback reply");
        assertThat(response.intent()).isEqualTo("ANSWER");
        assertThat(response.memoryDelta()).isEqualTo(DialogueResponseContract.MemoryDelta.empty());
        assertThat(DialogueResponseContract.schema()).containsEntry("additionalProperties", false);
    }
}
