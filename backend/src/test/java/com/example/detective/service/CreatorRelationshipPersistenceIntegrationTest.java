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
        var adrianView = new RelationshipInput("adrian", "vivienne", "Vivienne's teammate",
                "I think she is selfish", List.of(new RelationshipEventInput("prize", "Our team helped her win")));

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

        creator.publish(owner.getId(), story.id());
        var draft = creator.createDraft(owner.getId(), story.id());
        assertThat(draft.relationships()).singleElement()
                .satisfies(saved -> assertThat(saved.relatedEvents()).singleElement()
                        .satisfies(link -> assertThat(link.interpretation()).isEqualTo("Our team helped her win")));
    }

    @Test
    void rejectsAnEventUnknownToTheRelationshipKnower() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Unknown relationship event"));
        var event = new EventInput("secret", "2026-09-15", null, "Secret meeting", "Private",
                0, List.of("vivienne"), false, List.of());
        var relationship = new RelationshipInput("adrian", "vivienne", null, null,
                List.of(new RelationshipEventInput("secret", null)));

        assertThatThrownBy(() -> creator.saveStory(owner.getId(), story.id(), document(
                story.title(), List.of(character("adrian", "Adrian"), character("vivienne", "Vivienne")),
                List.of(event), List.of(relationship)
        ))).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("does not know relationship event secret");
    }

    private CharacterInput character(String key, String name) {
        return new CharacterInput(key, name, name.substring(0, 2), "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, List.of(), List.of(), Map.of(), null);
    }

    private SaveStoryDocument document(
            String title, List<CharacterInput> characters, List<EventInput> events,
            List<RelationshipInput> relationships
    ) {
        return new SaveStoryDocument(title, null, null, characters, List.of(), List.of(), List.of(), events,
                relationships, List.of(new StateInput("state-1", 1, null, null, 0, List.of())), List.of());
    }
}
