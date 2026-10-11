package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.config.SystemTestingUserInitializer;
import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.repository.UserRepository;
import com.example.detective.support.PostgresIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CreatorStoryValidationIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private CreatorService creator;

    @Autowired
    private UserRepository users;

    @Test
    void savesPublishesAndClonesEvidenceAndKnowledgeWithoutAuthoredStates() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Tree-free story"));
        var fact = new FactInput("public-fact", "Public knowledge", null, true, List.of("witness"));
        var evidence = new EvidenceInput("initial-report", "Initial report", "Scene report", "DOCUMENT",
                "Retained report content", "", true, 0, List.of(fact.key()), List.of("witness"));
        var character = new CharacterInput("witness", "Witness", "WI", "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, List.of(fact.key()), List.of(fact.key()), Map.of(), evidence.key());
        var request = new SaveStoryDocument(story.title(), null, null, List.of(character), List.of(fact),
                List.of(evidence), List.of(), List.of(), List.of(), List.of());

        creator.saveStory(owner.getId(), story.id(), request);
        creator.saveStory(owner.getId(), story.id(), request);
        var published = creator.publish(owner.getId(), story.id());
        var draft = creator.createDraft(owner.getId(), story.id());

        assertThat(published.version().status()).isEqualTo("PUBLISHED");
        assertThat(draft.version().status()).isEqualTo("DRAFT");
        assertThat(draft.version().id()).isNotEqualTo(published.version().id());
        assertThat(draft.evidence()).singleElement().satisfies(saved -> {
            assertThat(saved.key()).isEqualTo(evidence.key());
            assertThat(saved.contentMarkdown()).isEqualTo(evidence.contentMarkdown());
            assertThat(saved.initialVisible()).isTrue();
            assertThat(saved.relatedFactKeys()).containsExactly(fact.key());
            assertThat(saved.relatedCharacterKeys()).containsExactly(character.key());
        });
        assertThat(draft.characters()).singleElement().satisfies(saved -> {
            assertThat(saved.knownFactKeys()).containsExactly(fact.key());
            assertThat(saved.priorStatementEvidenceKey()).isEqualTo(evidence.key());
        });
        assertThat(draft.facts()).singleElement().satisfies(saved -> assertThat(saved.publiclyKnown()).isTrue());
    }

    @Test
    void rejectsEventWithUnknownCharacterWithoutChangingTheDraft() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Original title"));
        var event = new EventInput(
                "event-1", "2026-09-15", null, "An event", null,
                0, List.of("missing-character"), false, List.of()
        );

        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), new SaveStoryDocument(
                "Changed title", null, null, List.of(), List.of(), List.of(), List.of(),
                List.of(event), List.of(), List.of()
        )))
                .isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("Unknown event event-1 related character");

        var reloaded = creator.getStory(owner.getId(), story.id());
        assertThat(reloaded.title()).isEqualTo("Original title");
        assertThat(reloaded.events()).isEmpty();
    }

    @Test
    void rejectsPublishingAnEmptyStoryAndKeepsItsDraftEditable() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Unfinished story"));

        assertThatThrownBy(() -> creator.publish(owner.getId(), story.id()))
                .isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("at least one character");

        var reloaded = creator.getStory(owner.getId(), story.id());
        assertThat(reloaded.version().status()).isEqualTo("DRAFT");
        assertThat(creator.saveStory(owner.getId(), story.id(), new SaveStoryDocument(
                "Still editable", null, null, List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of()
        )).title()).isEqualTo("Still editable");
    }
}
