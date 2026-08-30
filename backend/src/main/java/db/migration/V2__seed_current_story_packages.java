  package db.migration;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

public class V2__seed_current_story_packages extends BaseJavaMigration {
    private static final String SHARED_INSTRUCTIONS =
            "story-packages/agents/GAME_INSTRUCTIONS.md";

    private static final String STORY_ROOT =
            "story-packages/stories/";

    private static final String EVIDENCE_ROOT =
            "story-packages/evidence/";
    private final JsonMapper objectMapper = JsonMapper.builder().build();

    @Override
    public void migrate(Context context) throws Exception {
        Resource[] manifestResources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:story-packages/stories/*/manifest.json");
        List<LegacyManifest> manifests = new ArrayList<>();
        for (Resource resource : manifestResources) {
            try (var input = resource.getInputStream()) {
                manifests.add(objectMapper.readValue(input, LegacyManifest.class));
            }
        }
        manifests.sort(Comparator.comparingInt(LegacyManifest::number));
        if (manifests.isEmpty()) {
            throw new IllegalStateException("No packaged story manifests were found for the initial migration.");
        }

        String sharedInstructions = readRequired(SHARED_INSTRUCTIONS);
        for (LegacyManifest manifest : manifests) {
            seedStory(context.getConnection(), manifest, sharedInstructions);
        }
    }

    private void seedStory(Connection connection, LegacyManifest manifest, String sharedInstructions) throws Exception {
        if (storyExists(connection, manifest.id())) {
            return;
        }

        String folder = manifest.id().replace('-', '_');
        UUID storyId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();

        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO stories (id, slug, case_number, code, title, description)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            statement.setObject(1, storyId);
            statement.setString(2, manifest.id());
            statement.setInt(3, manifest.number());
            statement.setString(4, manifest.code());
            statement.setString(5, manifest.title());
            statement.setString(6, null);
            statement.executeUpdate();
        }

        String storyPath = STORY_ROOT + folder + "/";
        String publicFacts = readRequired(storyPath + "PUBLIC_FACTS.md");
        String solutionMarkdown = readOptional(storyPath + "CASE.md");
        String researchNotes = readOptional(storyPath + "RESEARCH_NOTES.md");
        String manifestJson = objectMapper.writeValueAsString(manifest);
        String solutionJson = manifest.solution() == null ? "{}" : objectMapper.writeValueAsString(manifest.solution());

        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO story_versions (
                    id, story_id, version_number, status, solution_markdown,
                    public_facts_markdown, research_notes_markdown, game_instructions_markdown,
                    dateline, location_label, victim_name, incident_location, incident_window,
                    initial_character_key, solution_json, manifest_json, published_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, CURRENT_TIMESTAMP)
                """)) {
            statement.setObject(1, versionId);
            statement.setObject(2, storyId);
            statement.setInt(3, 1);
            statement.setString(4, "PUBLISHED");
            statement.setString(5, solutionMarkdown);
            statement.setString(6, publicFacts);
            statement.setString(7, researchNotes);
            statement.setString(8, sharedInstructions);
            statement.setString(9, manifest.dateline());
            statement.setString(10, manifest.locationLabel());
            statement.setString(11, manifest.victimName());
            statement.setString(12, manifest.location());
            statement.setString(13, manifest.window());
            statement.setString(14, manifest.initialRoleId());
            statement.setString(15, solutionJson);
            statement.setString(16, manifestJson);
            statement.executeUpdate();
        }

        insertPrimaryLocation(connection, versionId, manifest);
        Map<String, UUID> characterIds = insertCharacters(connection, versionId, folder, manifest);
        Map<String, UUID> evidenceIds = insertEvidence(connection, versionId, folder, manifest);
        linkPriorStatements(connection, characterIds, evidenceIds, manifest.priorStatements());
        insertUnlockRules(connection, versionId, characterIds, evidenceIds, manifest.evidence());
    }

    private boolean storyExists(Connection connection, String slug) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM stories WHERE slug = ?")) {
            statement.setString(1, slug);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private void insertPrimaryLocation(Connection connection, UUID versionId, LegacyManifest manifest) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO locations (id, story_version_id, location_key, name, description, location_type)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, versionId);
            statement.setString(3, "primary-scene");
            statement.setString(4, manifest.location());
            statement.setString(5, manifest.locationLabel());
            statement.setString(6, "PRIMARY_SCENE");
            statement.executeUpdate();
        }
    }

    private Map<String, UUID> insertCharacters(
            Connection connection,
            UUID versionId,
            String folder,
            LegacyManifest manifest
    ) throws SQLException, IOException {
        Map<String, UUID> ids = new HashMap<>();
        String sql = """
                INSERT INTO characters (
                    id, story_version_id, character_key, name, initials, character_type,
                    public_description, personality, hidden_background, opening_message,
                    prompt_markdown, timeline_markdown, demo_reply, sort_order
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < manifest.roles().size(); index++) {
                LegacyRole role = manifest.roles().get(index);
                UUID characterId = UUID.randomUUID();
                ids.put(role.id(), characterId);

                statement.setObject(1, characterId);
                statement.setObject(2, versionId);
                statement.setString(3, role.id());
                statement.setString(4, role.name());
                statement.setString(5, role.shortLabel());
                statement.setString(6, "case-assistant".equals(role.id()) ? "INVESTIGATOR_ASSISTANT" : "WITNESS");
                statement.setString(7, role.relation());
                statement.setString(8, null);
                statement.setString(9, null);
                statement.setString(10, role.opening());
                statement.setString(11, readRequired(STORY_ROOT + folder + "/roles/" + role.id() + ".md"));
                statement.setString(12, readRequired(STORY_ROOT + folder + "/timelines/" + role.id() + ".md"));
                statement.setString(13, role.demoReply());
                statement.setInt(14, index);
                statement.addBatch();
            }
            statement.executeBatch();
        }
        return ids;
    }

    private Map<String, UUID> insertEvidence(
            Connection connection,
            UUID versionId,
            String folder,
            LegacyManifest manifest
    ) throws SQLException, IOException {
        Map<String, UUID> ids = new HashMap<>();
        String sql = """
                INSERT INTO evidence (
                    id, story_version_id, evidence_key, title, description, evidence_type,
                    content_markdown, file_url, initial_visible, sort_order
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < manifest.evidence().size(); index++) {
                LegacyEvidence evidence = manifest.evidence().get(index);
                UUID evidenceId = UUID.randomUUID();
                ids.put(evidence.id(), evidenceId);

                statement.setObject(1, evidenceId);
                statement.setObject(2, versionId);
                statement.setString(3, evidence.id());
                statement.setString(4, evidence.title());
                statement.setString(5, null);
                statement.setString(6, evidence.group());
                statement.setString(7, readRequired(EVIDENCE_ROOT + folder + "/" + evidence.id() + ".md"));
                statement.setString(8, null);
                statement.setBoolean(9, Boolean.TRUE.equals(evidence.initial()));
                statement.setInt(10, index);
                statement.addBatch();
            }
            statement.executeBatch();
        }
        return ids;
    }

    private void linkPriorStatements(
            Connection connection,
            Map<String, UUID> characterIds,
            Map<String, UUID> evidenceIds,
            Map<String, String> priorStatements
    ) throws SQLException {
        if (priorStatements == null || priorStatements.isEmpty()) {
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE characters SET prior_statement_evidence_id = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
            for (Map.Entry<String, String> entry : priorStatements.entrySet()) {
                UUID characterId = characterIds.get(entry.getKey());
                UUID evidenceId = evidenceIds.get(entry.getValue());
                if (characterId == null || evidenceId == null) {
                    throw new IllegalStateException("Invalid prior-statement mapping: " + entry);
                }
                statement.setObject(1, evidenceId);
                statement.setObject(2, characterId);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void insertUnlockRules(
            Connection connection,
            UUID versionId,
            Map<String, UUID> characterIds,
            Map<String, UUID> evidenceIds,
            List<LegacyEvidence> evidenceItems
    ) throws SQLException, IOException {
        String ruleSql = """
                INSERT INTO rules (
                    id, story_version_id, rule_key, name, condition_json, enabled, evaluation_order
                ) VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)
                """;
        String actionSql = """
                INSERT INTO rule_actions (
                    id, rule_id, action_order, action_type, target_type, target_id, configuration_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?::jsonb)
                """;
        try (PreparedStatement ruleStatement = connection.prepareStatement(ruleSql);
             PreparedStatement actionStatement = connection.prepareStatement(actionSql)) {
            for (int index = 0; index < evidenceItems.size(); index++) {
                LegacyEvidence evidence = evidenceItems.get(index);
                JsonNode condition = buildCondition(evidence, characterIds);
                if (condition == null) {
                    continue;
                }

                UUID ruleId = UUID.randomUUID();
                ruleStatement.setObject(1, ruleId);
                ruleStatement.setObject(2, versionId);
                ruleStatement.setString(3, "unlock-evidence-" + evidence.id());
                ruleStatement.setString(4, "Unlock " + evidence.title());
                ruleStatement.setString(5, objectMapper.writeValueAsString(condition));
                ruleStatement.setBoolean(6, true);
                ruleStatement.setInt(7, index);
                ruleStatement.addBatch();

                ObjectNode configuration = objectMapper.createObjectNode();
                configuration.put("evidenceKey", evidence.id());
                actionStatement.setObject(1, UUID.randomUUID());
                actionStatement.setObject(2, ruleId);
                actionStatement.setInt(3, 0);
                actionStatement.setString(4, "UNLOCK_EVIDENCE");
                actionStatement.setString(5, "EVIDENCE");
                actionStatement.setObject(6, evidenceIds.get(evidence.id()));
                actionStatement.setString(7, objectMapper.writeValueAsString(configuration));
                actionStatement.addBatch();
            }
            ruleStatement.executeBatch();
            actionStatement.executeBatch();
        }
    }

    private JsonNode buildCondition(LegacyEvidence evidence, Map<String, UUID> characterIds) {
        ArrayNode conditions = objectMapper.createArrayNode();
        if (evidence.keywords() != null && !evidence.keywords().isEmpty()) {
            ObjectNode messageCondition = conditions.addObject();
            messageCondition.put("type", "MESSAGE_CONTAINS_ANY");
            ArrayNode keywords = messageCondition.putArray("keywords");
            evidence.keywords().forEach(keywords::add);
        }
        if (evidence.roleUnlock() != null && !evidence.roleUnlock().isBlank()) {
            UUID characterId = characterIds.get(evidence.roleUnlock());
            if (characterId == null) {
                throw new IllegalStateException("Unknown role unlock target: " + evidence.roleUnlock());
            }
            ObjectNode characterCondition = conditions.addObject();
            characterCondition.put("type", "CHARACTER_OPENED");
            characterCondition.put("characterId", characterId.toString());
            characterCondition.put("characterKey", evidence.roleUnlock());
        }
        if (conditions.isEmpty()) {
            return null;
        }
        if (conditions.size() == 1) {
            return conditions.get(0);
        }
        ObjectNode anyCondition = objectMapper.createObjectNode();
        anyCondition.put("type", "OR");
        anyCondition.set("conditions", conditions);
        return anyCondition;
    }

    private String readRequired(String path) throws IOException {
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            throw new IllegalStateException("Required story resource is missing: " + path);
        }
        try (var input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private String readOptional(String path) throws IOException {
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return null;
        }
        try (var input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record LegacyManifest(
            String id,
            int number,
            String code,
            String title,
            String dateline,
            String locationLabel,
            String victimName,
            String location,
            String window,
            String initialRoleId,
            List<LegacyRole> roles,
            List<LegacyEvidence> evidence,
            Map<String, String> priorStatements,
            JsonNode solution
    ) {
    }

    private record LegacyRole(
            String id,
            String name,
            @com.fasterxml.jackson.annotation.JsonProperty("short") String shortLabel,
            String relation,
            String opening,
            String demoReply
    ) {
    }

    private record LegacyEvidence(
            String id,
            String title,
            String group,
            Boolean initial,
            List<String> keywords,
            String roleUnlock
    ) {
    }
}
