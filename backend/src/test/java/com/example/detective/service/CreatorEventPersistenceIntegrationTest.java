package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.config.SystemTestingUserInitializer;
import com.example.detective.repository.UserRepository;
import com.example.detective.support.PostgresIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CreatorEventPersistenceIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private CreatorService creator;

    @Autowired
    private UserRepository users;

    @Test
    void savesAndReloadsPublicHistoricalEventWithoutKnownByCharacters() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Event persistence test"));
        var character = new CharacterInput(
                "character-witness", "Witness", "WI", "WITNESS", null, true, "",
                "", "", "", "", "", "", 0,
                List.of(), List.of(), Map.of(), null
        );
        var event = new EventInput(
                "event-public", "2026-09-15", null, "Public event", "Visible to everyone",
                0, List.of(character.key()), true, List.of()
        );
        var version = new VersionInput(
                null, null, null, null, null, null,
                null, null, null, null, null, null
        );
        var rootState = new StateInput("state-1", 1, null, null, null, null, 0, List.of());

        creator.saveStory(owner.getId(), story.id(), new SaveStoryDocument(
                story.title(), story.description(), version, List.of(character), List.of(), List.of(),
                List.of(), List.of(event), List.of(rootState), List.of()
        ));

        var reloaded = creator.getStory(owner.getId(), story.id());

        assertThat(reloaded.events()).singleElement().satisfies(saved -> {
            assertThat(saved.key()).isEqualTo(event.key());
            assertThat(saved.title()).isEqualTo(event.title());
            assertThat(saved.date()).isEqualTo(event.date());
            assertThat(saved.characterKeys()).containsExactly(character.key());
            assertThat(saved.publiclyKnown()).isTrue();
            assertThat(saved.knowledge()).isEmpty();
        });
        assertThat(reloaded.characters()).singleElement()
                .satisfies(saved -> assertThat(saved.dialogueAvailable()).isTrue());
    }
}
