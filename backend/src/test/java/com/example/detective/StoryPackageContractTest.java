package com.example.detective;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoryPackageContractTest {
    private static final Path PACKAGE_ROOT = Path.of("src/main/resources/story-packages");
    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Test
    void preservesBothStoriesAndEveryExplicitManifestRecord() throws IOException {
        List<Path> storyFolders;
        try (var stream = Files.list(PACKAGE_ROOT.resolve("stories"))) {
            storyFolders = stream.filter(Files::isDirectory).sorted().toList();
        }

        int characters = 0;
        int evidence = 0;
        int initialEvidence = 0;
        int unlockRules = 0;

        for (Path storyFolder : storyFolders) {
            JsonNode manifest = objectMapper.readTree(Files.readString(storyFolder.resolve("manifest.json")));
            String folder = storyFolder.getFileName().toString();

            for (JsonNode role : manifest.path("roles")) {
                String roleId = role.path("id").asText();
                assertTrue(Files.isRegularFile(storyFolder.resolve("roles").resolve(roleId + ".md")));
                assertTrue(Files.isRegularFile(storyFolder.resolve("timelines").resolve(roleId + ".md")));
                characters++;
            }

            for (JsonNode item : manifest.path("evidence")) {
                String evidenceId = item.path("id").asText();
                assertTrue(Files.isRegularFile(PACKAGE_ROOT.resolve("evidence").resolve(folder).resolve(evidenceId + ".md")));
                evidence++;
                if (item.path("initial").asBoolean(false)) {
                    initialEvidence++;
                }
                if (item.has("keywords") || item.has("roleUnlock")) {
                    unlockRules++;
                }
            }
        }

        assertEquals(2, storyFolders.size());
        assertEquals(20, characters);
        assertEquals(83, evidence);
        assertEquals(17, initialEvidence);
        assertEquals(66, unlockRules);
    }

    @Test
    void schemaContainsEveryPlannedPersistenceTable() throws IOException {
        String schema = Files.readString(Path.of("src/main/resources/db/migration/V1__create_platform_schema.sql"));
        for (String table : List.of(
                "users", "stories", "story_versions", "characters", "locations", "timeline_events",
                "facts", "character_facts", "evidence", "evidence_facts", "rules", "rule_actions",
                "game_sessions", "session_facts", "session_evidence", "session_events", "conversations",
                "messages", "conversation_summaries"
        )) {
            assertTrue(schema.contains("CREATE TABLE " + table + " ("), "Missing table " + table);
        }
    }
}
