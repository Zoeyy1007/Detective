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
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CreatorRelationshipPersistenceIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private CreatorService creator;

    @Autowired
    private UserRepository users;

    @Test
    void savesDirectedViewsAndEventLinksAcrossPublishedAndDraftVersions() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Relationship persistence"));
        var adrian = character("adrian", "Adrian");
        var vivienne = character("vivienne", "Vivienne");
        var event = new EventInput("prize", "2026-09-15", null, "Prize decision", "Vivienne kept the prize",
                0, List.of("adrian", "vivienne"), true, List.of());
        var adrianView = new RelationshipInput("adrian", "vivienne", true, "Vivienne's teammate",
                "I think she is selfish", List.of(),
                List.of(new RelationshipEventInput("prize", "Our team helped her win")));

        creator.saveStory(owner.getId(), story.id(), document(story.title(), List.of(adrian, vivienne),
                List.of(event), List.of(adrianView)));
        var reloaded = creator.getStory(owner.getId(), story.id());
        assertThat(reloaded.relationships()).singleElement().satisfies(saved -> {
            assertThat(saved.knowerCharacterKey()).isEqualTo("adrian");
            assertThat(saved.knownCharacterKey()).isEqualTo("vivienne");
            assertThat(saved.viewOfCharacter()).isEqualTo("I think she is selfish");
            assertThat(saved.relatedEvents()).singleElement()
                    .satisfies(link -> assertThat(link.eventKey()).isEqualTo("prize"));
        });

        var published = creator.publish(owner.getId(), story.id());
        assertThat(published.relationships()).hasSize(2);
        assertThat(published.relationships()).filteredOn(item -> !item.knows()).singleElement()
                .satisfies(saved -> {
                    assertThat(saved.knowerCharacterKey()).isEqualTo("vivienne");
                    assertThat(saved.knownCharacterKey()).isEqualTo("adrian");
                });
        var draft = creator.createDraft(owner.getId(), story.id());
        assertThat(draft.relationships()).filteredOn(RelationshipDocument::knows).singleElement()
                .satisfies(saved -> assertThat(saved.relatedEvents()).singleElement()
                        .satisfies(link -> assertThat(link.interpretation()).isEqualTo("Our team helped her win")));
    }

    @Test
    void rejectsAnEventUnknownToTheRelationshipKnower() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Unknown relationship event"));
        var event = new EventInput("secret", "2026-09-15", null, "Secret meeting", "Private",
                0, List.of("vivienne"), false, List.of());
        var relationship = new RelationshipInput("adrian", "vivienne", true, null, null, List.of(),
                List.of(new RelationshipEventInput("secret", null)));

        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), document(
                story.title(), List.of(character("adrian", "Adrian"), character("vivienne", "Vivienne")),
                List.of(event), List.of(relationship)
        ))).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("does not know relationship event secret");
    }

    @Test
    void rejectsOmittedAndNullRelationshipEntriesWithoutChangingStoredData() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Original title"));
        var characters = List.of(character("adrian", "Adrian"), character("vivienne", "Vivienne"));
        creator.saveStory(owner.getId(), story.id(), document("Original title", characters, List.of(), List.of()));

        var omitted = new SaveStoryDocument(
                "Changed title", null, null, characters, List.of(), List.of(), List.of(), List.of(),
                null, List.of(new StateInput("state-1", 1, null, null, null, null, 0, List.of())), List.of()
        );
        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), omitted))
                .isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("Relationships must be included");

        var nullRelationship = new SaveStoryDocument(
                "Changed title", null, null, characters, List.of(), List.of(), List.of(), List.of(),
                Arrays.asList((RelationshipInput) null),
                List.of(new StateInput("state-1", 1, null, null, null, null, 0, List.of())), List.of()
        );
        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), nullRelationship))
                .isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("Relationships cannot contain null entries");

        var nullEvent = new RelationshipInput(
                "adrian", "vivienne", true, null, null, List.of(),
                Arrays.asList((RelationshipEventInput) null)
        );
        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), document(
                "Changed title", characters, List.of(), List.of(nullEvent)
        ))).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("Relationship events cannot contain null entries");

        var reloaded = creator.getStory(owner.getId(), story.id());
        assertThat(reloaded.title()).isEqualTo("Original title");
        assertThat(reloaded.relationships()).isEmpty();
    }

    @Test
    void savesSeparateFactLinksAndRequiresTheKnowerToKnowTheFact() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Relationship facts"));
        var secret = new FactInput("secret-lover", "They are secret lovers", null, false, List.of());
        var adrian = character("adrian", "Adrian", List.of("secret-lover"), List.of("secret-lover"));
        var vivienne = character("vivienne", "Vivienne");
        var relationship = new RelationshipInput(
                "adrian", "vivienne", true, "Old friends", null,
                List.of("secret-lover"), List.of()
        );
        var request = new SaveStoryDocument(
                story.title(), null, null, List.of(adrian, vivienne), List.of(secret), List.of(), List.of(), List.of(),
                List.of(relationship),
                List.of(new StateInput("state-1", 1, null, null, null, null, 0, List.of())), List.of()
        );

        assertThat(creator.saveStory(owner.getId(), story.id(), request).relationships()).singleElement()
                .extracting(RelationshipDocument::relatedFactKeys)
                .isEqualTo(List.of("secret-lover"));

        var unknownFactRelationship = new RelationshipInput(
                "vivienne", "adrian", true, null, null, List.of("secret-lover"), List.of()
        );
        var invalid = new SaveStoryDocument(
                story.title(), null, null, List.of(adrian, vivienne), List.of(secret), List.of(), List.of(), List.of(),
                List.of(unknownFactRelationship),
                List.of(new StateInput("state-1", 1, null, null, null, null, 0, List.of())), List.of()
        );
        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), invalid))
                .isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("does not know relationship fact secret-lover");
    }

    private CharacterInput character(String key, String name) {
        return character(key, name, List.of(), List.of());
    }

    private CharacterInput character(
            String key, String name, List<String> knownFactKeys, List<String> revealableFactKeys
    ) {
        return new CharacterInput(key, name, name.substring(0, 2), "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, knownFactKeys, revealableFactKeys, Map.of(), null);
    }

    private SaveStoryDocument document(
            String title, List<CharacterInput> characters, List<EventInput> events,
            List<RelationshipInput> relationships
    ) {
        return new SaveStoryDocument(title, null, null, characters, List.of(), List.of(), List.of(), events,
                relationships,
                List.of(new StateInput("state-1", 1, null, null, null, null, 0, List.of())), List.of());
    }
}
