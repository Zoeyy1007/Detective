package db.migration;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.databind.json.JsonMapper;

public class V19__restore_packaged_game_instructions extends BaseJavaMigration {
    private static final String SHARED_INSTRUCTIONS = "story-packages/agents/GAME_INSTRUCTIONS.md";
    private final JsonMapper json = JsonMapper.builder().build();

    @Override
    public void migrate(Context context) throws Exception {
        String instructions;
        ClassPathResource instructionResource = new ClassPathResource(SHARED_INSTRUCTIONS);
        try (var input = instructionResource.getInputStream()) {
            instructions = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        Map<String, String> solutionsByStory = new LinkedHashMap<>();
        var manifests = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:story-packages/stories/*/manifest.json");
        for (var manifest : manifests) {
            try (var input = manifest.getInputStream()) {
                var root = json.readTree(input);
                String slug = root.path("id").asText("").trim();
                if (!slug.isBlank()) solutionsByStory.put(slug, root.path("solution").toString());
            }
        }

        try (PreparedStatement statement = context.getConnection().prepareStatement("""
                UPDATE story_versions version
                SET game_instructions_markdown = COALESCE(version.game_instructions_markdown, ?),
                    solution_json = ?::jsonb
                FROM stories story
                WHERE version.story_id = story.id
                  AND story.slug = ?
                """)) {
            for (var story : solutionsByStory.entrySet()) {
                statement.setString(1, instructions);
                statement.setString(2, story.getValue());
                statement.setString(3, story.getKey());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }
}
