package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.config.SystemTestingUserInitializer;
import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.repository.UserRepository;
import com.example.detective.support.PostgresIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CreatorStoryValidationIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private CreatorService creator;

    @Autowired
    private UserRepository users;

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
