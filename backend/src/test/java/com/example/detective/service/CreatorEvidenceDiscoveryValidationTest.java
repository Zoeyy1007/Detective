package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.model.EvidenceCategory;
import com.example.detective.model.EvidenceDiscoveryConfiguration.*;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CreatorEvidenceDiscoveryValidationTest {
    private final CreatorDocumentValidator validator = new CreatorDocumentValidator(new ConditionEvaluator());
    private final TestimonyDiscovery firstReply = new TestimonyDiscovery("witness", UnlockMode.FIRST_SUBSTANTIVE_REPLY, null);
    private final RecordSearch search = new RecordSearch("CCTV", List.of(), List.of("Micy Mall"), List.of(),
            List.of("mall camera"), "Parking-lot camera index.");

    @Test
    void acceptsInitialEvidenceAndBothTestimonyModesAndRecordSearch() {
        assertThatCode(() -> validate(item(true, EvidenceCategory.TESTIMONY, null, null), true)).doesNotThrowAnyException();
        assertThatCode(() -> validate(item(false, EvidenceCategory.TESTIMONY, firstReply, null), true)).doesNotThrowAnyException();
        assertThatCode(() -> validate(item(false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("witness", UnlockMode.DISCLOSURE,
                        new DisclosureCondition(MatchMode.ALL, List.of("fact"), List.of("event"))), null), true))
                .doesNotThrowAnyException();
        assertThatCode(() -> validate(item(false, EvidenceCategory.RECORD, null, search), true)).doesNotThrowAnyException();
    }

    @Test
    void allowsAbsentDiscoveryConfigurationInDraftsButRejectsItOnPublication() {
        for (EvidenceCategory category : EvidenceCategory.values()) {
            assertThatCode(() -> validate(item(false, category, null, null), false)).doesNotThrowAnyException();
            rejects(item(false, category, null, null), true, "before publishing");
        }
    }

    @Test
    void rejectsConflictingConfigurationAndMissingCategory() {
        rejects(item(true, EvidenceCategory.RECORD, null, search), false, "initially visible");
        rejects(item(false, EvidenceCategory.TESTIMONY, firstReply, search), false, "record search");
        rejects(item(false, EvidenceCategory.RECORD, firstReply, search), false, "testimony configuration");
        rejects(item(false, null, null, null), false, "requires a category");
    }

    @Test
    void rejectsInvalidDisclosureReferencesAndModes() {
        rejects(item(false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("missing", UnlockMode.FIRST_SUBSTANTIVE_REPLY, null), null), false, "testimony character");
        rejects(item(false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("witness", null, null), null), false, "unlock mode");
        rejects(item(false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("witness", UnlockMode.DISCLOSURE, null), null), false, "disclosure condition");
        for (var condition : List.of(
                new DisclosureCondition(MatchMode.ANY, List.of("missing"), List.of()),
                new DisclosureCondition(MatchMode.ANY, List.of(), List.of("missing")),
                new DisclosureCondition(MatchMode.ANY, List.of(), List.of()),
                new DisclosureCondition(null, List.of("fact"), List.of())
        )) {
            rejects(item(false, EvidenceCategory.TESTIMONY,
                    new TestimonyDiscovery("witness", UnlockMode.DISCLOSURE, condition), null), false, "Evidence evidence");
        }
        rejects(item(false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("witness", UnlockMode.FIRST_SUBSTANTIVE_REPLY,
                        new DisclosureCondition(MatchMode.ANY, List.of("fact"), List.of())), null), false, "first reply");
    }

    @Test
    void rejectsMalformedOrUnusableSearchMetadata() {
        for (var invalidSearch : List.of(
                new RecordSearch("", List.of(), List.of(), List.of(), List.of("camera"), "Index"),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), List.of("camera"), ""),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), List.of(), "Index"),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), Arrays.asList((String) null), "Index"),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), List.of(" "), "Index"),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), List.of("camera", "camera"), "Index"),
                new RecordSearch("CCTV", List.of(), List.of(), List.of(), List.of("x".repeat(281)), "Index")
        )) {
            rejects(item(false, EvidenceCategory.RECORD, null, invalidSearch), false, "Evidence evidence");
        }
    }

    private EvidenceInput item(boolean initial, EvidenceCategory category, TestimonyDiscovery testimony, RecordSearch recordSearch) {
        return new EvidenceInput("evidence", "Evidence", "", "DOCUMENT", "Content", "", initial, 0,
                List.of(), List.of(), category, testimony, recordSearch);
    }

    private void rejects(EvidenceInput item, boolean publishing, String message) {
        assertThatThrownBy(() -> validate(item, publishing)).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining(message);
    }

    private void validate(EvidenceInput item, boolean publishing) {
        var character = new CharacterInput("witness", "Witness", "WI", "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, List.of("fact"), List.of("fact"), Map.of(), null);
        var fact = new FactInput("fact", "Fact", null, false, List.of());
        var event = new EventInput("event", "2026-09-15", null, "Event", null,
                0, List.of("witness"), false, List.of());
        validator.validateDocument(validator.emptyVersion(), List.of(character), List.of(fact), List.of(item),
                List.of(), List.of(event), List.of(), List.of(), publishing);
    }
}
