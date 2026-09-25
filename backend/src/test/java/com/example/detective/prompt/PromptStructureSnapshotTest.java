package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.detective.config.LlmProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class PromptStructureSnapshotTest {
    private final PromptRenderer renderer = new PromptRenderer(
            new ClassPathResource("prompts/dialogue-policy.md"),
            new ClassPathResource("prompts/character-dialogue.md"),
            new ClassPathResource("prompts/case-assistant-dialogue.md"),
            new CharacterPromptRenderer(), new CaseAssistantPromptRenderer(),
            new PromptBudgeter(new LlmProperties())
    );

    @Test
    void characterSectionOrderMatchesSnapshot() throws IOException {
        var context = new AuthorizedPromptContext.CharacterContext(
                "Story policy", worldContext(), "Public facts", persona(), facts(), events(), evidence("prior"),
                List.of(evidence("current")), List.of(evidence("previous")),
                new ConversationMemory(1, List.of(), List.of(), List.of("question"), List.of("topic"), ""),
                List.of()
        );

        assertThat(sectionManifest(renderer.render(context).instructions()))
                .isEqualTo(snapshot("character-dialogue-v1.txt"));
    }

    @Test
    void caseAssistantSectionOrderMatchesSnapshot() throws IOException {
        var context = new AuthorizedPromptContext.CaseAssistantContext(
                "Story policy", worldContext(), "Public facts", persona(), facts(), events(),
                List.of(evidence("current")), List.of(evidence("previous")),
                List.of(evidence("retrieved")),
                List.of(new AuthorizedPromptContext.InterviewExcerpt(
                        "witness", "Witness", UUID.fromString("00000000-0000-0000-0000-000000000201"),
                        "WITNESS_TESTIMONY", "Statement"
                )),
                new ConversationMemory(1, List.of(), List.of(), List.of("question"), List.of("topic"), ""),
                List.of()
        );

        assertThat(sectionManifest(renderer.render(context).instructions()))
                .isEqualTo(snapshot("case-assistant-dialogue-v1.txt"));
    }

    private String sectionManifest(String prompt) {
        return prompt.lines().filter(line -> line.startsWith("## "))
                .reduce((left, right) -> left + "\n" + right).orElse("");
    }

    private String snapshot(String filename) throws IOException {
        return new ClassPathResource("prompt-snapshots/" + filename)
                .getContentAsString(StandardCharsets.UTF_8).trim();
    }

    private AuthorizedPromptContext.Persona persona() {
        return new AuthorizedPromptContext.Persona("Name", "Role", "Personality", "Background", "Timeline");
    }

    private AuthorizedPromptContext.WorldContext worldContext() {
        return new AuthorizedPromptContext.WorldContext("Setting", "Norms", "Rules");
    }

    private List<AuthorizedPromptContext.FactEntry> facts() {
        return List.of(new AuthorizedPromptContext.FactEntry(
                "fact", "Statement", "Description", AuthorizedPromptContext.FactScope.PERSONAL, true, true
        ));
    }

    private List<AuthorizedPromptContext.EventEntry> events() {
        return List.of(new AuthorizedPromptContext.EventEntry(
                "event", "10:00", "Event", "Description", AuthorizedPromptContext.EventScope.PERSONAL,
                false, ""
        ));
    }

    private AuthorizedPromptContext.EvidenceEntry evidence(String key) {
        return new AuthorizedPromptContext.EvidenceEntry(key, "Evidence", "Description", "Content");
    }
}
