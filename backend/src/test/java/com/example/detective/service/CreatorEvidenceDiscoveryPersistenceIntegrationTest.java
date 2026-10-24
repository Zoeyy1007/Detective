package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.detective.config.SystemTestingUserInitializer;
import com.example.detective.dto.CreateGameRequest;
import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.model.EvidenceCategory;
import com.example.detective.model.EvidenceDiscoveryConfiguration.*;
import com.example.detective.repository.UserRepository;
import com.example.detective.support.PostgresIntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

class CreatorEvidenceDiscoveryPersistenceIntegrationTest extends PostgresIntegrationTest {
    @Autowired private CreatorService creator;
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private GameSessionService games;
    @Autowired private StoryService stories;

    @Test
    void savesReloadsAndClonesBothCategoriesWithAnExplicitTestimonyOwner() {
        var owner = owner();
        var story = creator.createStory(owner, new CreateStoryRequest("Discovery persistence"));
        var character = character();
        var fact = new FactInput("alibi", "Claims to have been at home", null, false, List.of("witness"));
        var event = new EventInput("departure", "2026-09-15", "21:15", "Departure", "Left the mall",
                0, List.of("witness"), false, List.of(new EventKnowledgeInput("witness", false, null, Map.of())));
        var testimony = new TestimonyDiscovery("witness", UnlockMode.DISCLOSURE,
                new DisclosureCondition(MatchMode.ANY, List.of("alibi"), List.of("departure")));
        var search = new RecordSearch("IDENTITY_RECORDS", List.of("Elias Mercer"), List.of(), List.of(),
                List.of("check Elias's background"), "Identity-history records for Elias Mercer.");
        var evidence = List.of(
                evidence("initial", true, EvidenceCategory.RECORD, null, null),
                evidence("statement", false, EvidenceCategory.TESTIMONY, testimony, null),
                evidence("first-statement", false, EvidenceCategory.TESTIMONY,
                        new TestimonyDiscovery("witness", UnlockMode.FIRST_SUBSTANTIVE_REPLY, null), null),
                evidence("record", false, EvidenceCategory.RECORD, null, search)
        );
        var request = new SaveStoryDocument(story.title(), null, null, List.of(character), List.of(fact),
                evidence, List.of(), List.of(event), List.of(), List.of());
        creator.saveStory(owner, story.id(), request);
        creator.saveStory(owner, story.id(), request);
        var reloaded = creator.getStory(owner, story.id());

        assertThat(reloaded.evidence()).filteredOn(item -> item.key().equals("statement")).singleElement()
                .satisfies(item -> {
                    assertThat(item.category()).isEqualTo(EvidenceCategory.TESTIMONY);
                    assertThat(item.testimony()).isEqualTo(testimony);
                    assertThat(item.recordSearch()).isNull();
                });
        assertThat(reloaded.evidence()).filteredOn(item -> item.key().equals("record")).singleElement()
                .satisfies(item -> assertThat(item.recordSearch()).isEqualTo(search));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM evidence item JOIN characters speaker ON speaker.id = item.testimony_character_id
                WHERE item.story_version_id = ? AND item.story_version_id = speaker.story_version_id
                """, Integer.class, reloaded.version().id())).isEqualTo(2);

        var published = creator.publish(owner, story.id());
        var cloned = creator.createDraft(owner, story.id());
        assertThat(cloned.version().id()).isNotEqualTo(published.version().id());
        for (var source : published.evidence()) {
            assertThat(cloned.evidence()).filteredOn(item -> item.key().equals(source.key())).singleElement()
                    .satisfies(item -> {
                        assertThat(item.category()).isEqualTo(source.category());
                        assertThat(item.testimony()).isEqualTo(source.testimony());
                        assertThat(item.recordSearch()).isEqualTo(source.recordSearch());
                    });
        }
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM evidence item JOIN characters speaker ON speaker.id = item.testimony_character_id
                WHERE item.story_version_id = ? AND speaker.story_version_id = ?
                """, Integer.class, cloned.version().id(), cloned.version().id())).isEqualTo(2);

        String slug = jdbc.queryForObject("SELECT slug FROM stories WHERE id = ?", String.class, story.id());
        var game = games.createGame(new CreateGameRequest(slug, UUID.randomUUID()), owner);
        assertThat(game.unlockedEvidence()).containsExactly("initial");
        var playerEvidence = games.getDiscoveredEvidence(game.id(), owner);
        assertThat(playerEvidence).singleElement().satisfies(item -> assertThat(item.category()).isEqualTo(EvidenceCategory.RECORD));
        String playerJson = JsonMapper.builder().build().writeValueAsString(stories.getPublishedStory(slug));
        assertThat(playerJson).contains("\"totalEvidence\":4")
                .doesNotContain("searchSynopsis", "check Elias's background", "disclosureCondition",
                        "\"evidence\":", "\"statement\"", "\"record\"");
    }

    @Test
    void oldClientSavesPreserveConfigurationAndIncompleteDraftsCannotBePublished() {
        var owner = owner();
        var story = creator.createStory(owner, new CreateStoryRequest("Compatibility"));
        var search = new RecordSearch("CCTV", List.of(), List.of("Micy Mall"), List.of(),
                List.of("mall cameras"), "Parking-lot camera index at Micy Mall.");
        creator.saveStory(owner, story.id(), request(story, List.of(evidence("camera", false, EvidenceCategory.RECORD, null, search))));
        var legacy = new EvidenceInput("camera", "Updated camera", "", "DOCUMENT", "Body", "", false, 0, List.of(), List.of());
        var saved = creator.saveStory(owner, story.id(), request(story, List.of(legacy)));
        assertThat(saved.evidence()).singleElement().satisfies(item -> assertThat(item.recordSearch()).isEqualTo(search));

        creator.saveStory(owner, story.id(), request(story, List.of(evidence("camera", false, EvidenceCategory.RECORD, null, null))));
        assertThatThrownBy(() -> creator.publish(owner, story.id())).isInstanceOf(InvalidCreatorDocumentException.class)
                .hasMessageContaining("camera").hasMessageContaining("before publishing");
        assertThat(creator.getStory(owner, story.id()).version().status()).isEqualTo("DRAFT");

        var initial = new EvidenceInput("camera", "Initial camera", "", "DOCUMENT", "Body", "", true, 0, List.of(), List.of());
        var initialSaved = creator.saveStory(owner, story.id(), request(story, List.of(initial)));
        assertThat(initialSaved.evidence()).singleElement().satisfies(item -> {
            assertThat(item.initialVisible()).isTrue();
            assertThat(item.recordSearch()).isNull();
        });
    }

    @Test
    void deletingTheTestimonyOwnerFailsValidationWithoutChangingStoredData() {
        var owner = owner();
        var story = creator.createStory(owner, new CreateStoryRequest("Testimony owner"));
        var statement = evidence("statement", false, EvidenceCategory.TESTIMONY,
                new TestimonyDiscovery("witness", UnlockMode.FIRST_SUBSTANTIVE_REPLY, null), null);
        creator.saveStory(owner, story.id(), request(story, List.of(statement)));
        assertThatThrownBy(() -> creator.saveStory(owner, story.id(), new SaveStoryDocument(
                "Changed title", null, null, List.of(), List.of(), List.of(statement),
                List.of(), List.of(), List.of(), List.of()
        ))).isInstanceOf(InvalidCreatorDocumentException.class).hasMessageContaining("testimony character");
        var stored = creator.getStory(owner, story.id());
        assertThat(stored.title()).isEqualTo(story.title());
        assertThat(stored.evidence()).singleElement().satisfies(item -> assertThat(item.testimony().characterKey()).isEqualTo("witness"));
    }

    private UUID owner() {
        return users.findByEmailIgnoreCase(SystemTestingUserInitializer.SYSTEM_EMAIL).orElseThrow().getId();
    }

    private CharacterInput character() {
        return new CharacterInput("witness", "Witness", "WI", "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, List.of("alibi"), List.of("alibi"), Map.of(), null);
    }

    private SaveStoryDocument request(StoryDocument story, List<EvidenceInput> evidence) {
        var character = new CharacterInput("witness", "Witness", "WI", "WITNESS", null, true, "",
                "", "", "", "", "", "", 0, List.of(), List.of(), Map.of(), null);
        return new SaveStoryDocument(story.title(), null, null, List.of(character), List.of(), evidence,
                List.of(), List.of(), List.of(), List.of());
    }

    private EvidenceInput evidence(
            String key, boolean initial, EvidenceCategory category, TestimonyDiscovery testimony, RecordSearch search
    ) {
        return new EvidenceInput(key, key, "", "DOCUMENT", "Authored content", "", initial, 0,
                List.of(), List.of(), category, testimony, search);
    }
}
