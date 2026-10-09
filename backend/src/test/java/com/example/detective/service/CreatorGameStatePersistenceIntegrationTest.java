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

class CreatorGameStatePersistenceIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private CreatorService creator;

    @Autowired
    private UserRepository users;

    @Test
    void savesAskedAboutAndAlternativeEventConditions() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("State conditions"));
        var clara = character();
        var affair = new EvidenceInput(
                "affair", "Vivienne and Leo's affair", "", "DOCUMENT", "Evidence", "",
                false, 0, List.of(), List.of()
        );
        var discovery = new EventInput(
                "affair-discovered", "2026-10-08", null, "Affair discovered", "",
                0, List.of(clara.key()), false, List.of()
        );
        var root = new StateInput("state-1", 1, null, null, null, null, 0, List.of());
        var askedOnly = new StateInput(
                "state-2", 2, root.key(), null, clara.key(), "Vivienne", 0, List.of(affair.key())
        );
        var eitherCondition = new StateInput(
                "state-3", 3, root.key(), discovery.key(), clara.key(), "Leo", 1, List.of()
        );

        var saved = creator.saveStory(owner.getId(), story.id(), new SaveStoryDocument(
                story.title(), null, null, List.of(clara), List.of(), List.of(affair), List.of(),
                List.of(discovery), List.of(), List.of(root, askedOnly, eitherCondition), List.of()
        ));

        assertThat(saved.states()).filteredOn(state -> state.key().equals("state-2")).singleElement()
                .satisfies(state -> {
                    assertThat(state.eventKey()).isNull();
                    assertThat(state.askedCharacterKey()).isEqualTo("clara");
                    assertThat(state.askedAboutKeyword()).isEqualTo("Vivienne");
                    assertThat(state.willUnlockEvidenceKeys()).containsExactly("affair");
                });
        assertThat(saved.states()).filteredOn(state -> state.key().equals("state-3")).singleElement()
                .satisfies(state -> {
                    assertThat(state.eventKey()).isEqualTo("affair-discovered");
                    assertThat(state.askedCharacterKey()).isEqualTo("clara");
                    assertThat(state.askedAboutKeyword()).isEqualTo("Leo");
                });
    }

    @Test
    void rejectsMissingOrPartialUnlockConditions() {
        var owner = users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow();
        var story = creator.createStory(owner.getId(), new CreateStoryRequest("Invalid state conditions"));
        var clara = character();
        var root = new StateInput("state-1", 1, null, null, null, null, 0, List.of());

        assertThatThrownBy(() -> save(story, owner.getId(), clara, List.of(
                root, new StateInput("state-2", 2, root.key(), null, null, null, 0, List.of())
        ))).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("requires at least one unlock condition");

        assertThatThrownBy(() -> save(story, owner.getId(), clara, List.of(
                root, new StateInput("state-2", 2, root.key(), null, clara.key(), null, 0, List.of())
        ))).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("both a character and a keyword");
    }

    private StoryDocument save(StoryDocument story, java.util.UUID ownerId, CharacterInput character,
            List<StateInput> states) {
        return creator.saveStory(ownerId, story.id(), new SaveStoryDocument(
                story.title(), null, null, List.of(character), List.of(), List.of(), List.of(), List.of(),
                List.of(), states, List.of()
        ));
    }

    private CharacterInput character() {
        return new CharacterInput(
                "clara", "Clara", "CL", "WITNESS", null, true, "", "", "", "", "", "", "",
                0, List.of(), List.of(), Map.of(), null
        );
    }
}
