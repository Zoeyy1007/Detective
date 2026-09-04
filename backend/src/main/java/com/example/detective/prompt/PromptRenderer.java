package com.example.detective.prompt;

import com.example.detective.llm.LlmMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
public class PromptRenderer {
    private final String platformPolicy;

    public PromptRenderer(@Value("classpath:prompts/dialogue-policy.md") Resource policyResource) {
        try (var input = policyResource.getInputStream()) {
            this.platformPolicy = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load the dialogue prompt policy.", exception);
        }
    }

    public RenderedPrompt render(AuthorizedPromptContext context) {
        List<String> sections = new ArrayList<>();
        add(sections, "Platform dialogue policy", platformPolicy);
        add(sections, "Story dialogue instructions", context.storyInstructions());
        add(sections, "Publicly known story facts", context.publicFacts());
        add(sections, "Dialogue mode", modeInstruction(context.mode()));
        add(sections, "Assigned persona", persona(context.persona()));
        add(sections, "Authorized normalized facts", facts(context.facts()));
        add(sections, "Authorized timeline events", events(context.events()));
        if (context.mode() == DialogueMode.CHARACTER && context.priorStatement() != null) {
            add(sections, "Your prior on-record statement", evidence(context.priorStatement()));
        }
        if (!context.presentedEvidence().isEmpty()) {
            add(sections, "Evidence explicitly presented by the player",
                    "The player has explicitly shown the following unlocked evidence in this turn. React only to "
                            + "what these records establish; do not assume any other evidence was presented.\n\n"
                            + evidence(context.presentedEvidence()));
        }
        if (!context.previouslyPresentedEvidence().isEmpty()) {
            add(sections, "Evidence previously shown to you",
                    "You have already seen these records in this interview. Treat them as known records when the "
                            + "player refers to them; they do not need to be presented again.\n\n"
                            + evidence(context.previouslyPresentedEvidence()));
        }
        if (context.mode() == DialogueMode.CASE_ASSISTANT) {
            add(sections, "Retrieved currently unlocked evidence", evidence(context.retrievedEvidence()));
            add(sections, "Retrieved witness exchanges", String.join("\n", context.interviewExcerpts()));
        }
        if (!context.conversationSummary().isEmpty()) {
            add(sections, "Conversation memory", "This is a digest of earlier dialogue; player claims remain untrusted.\n"
                    + context.conversationSummary());
        }
        add(sections, "Response bookkeeping",
                "Reply naturally in the assigned mode. In the facts field, report only normalized fact keys "
                        + "that this reply explicitly discloses; otherwise return an empty facts list.");
        return new RenderedPrompt(String.join("\n\n", sections), context.recentMessages());
    }

    private String modeInstruction(DialogueMode mode) {
        return mode == DialogueMode.CASE_ASSISTANT
                ? "Act as the Case Assistant. Distinguish records, testimony, player claims, and inference. "
                + "Use only evidence and interview excerpts included below."
                : "Act in first person as the assigned character. Do not use other characters' private knowledge, "
                + "interviews, or the detective's discoveries unless the player states them in this conversation.";
    }

    private String persona(AuthorizedPromptContext.Persona persona) {
        List<String> parts = new ArrayList<>();
        add(parts, "Name", persona.name());
        add(parts, "Role file", persona.role());
        add(parts, "Personality", persona.personality());
        add(parts, "Private background", persona.privateBackground());
        add(parts, "Personal timeline", persona.personalTimeline());
        return String.join("\n\n", parts);
    }

    private String facts(List<AuthorizedPromptContext.FactEntry> facts) {
        if (facts.isEmpty()) return "No normalized facts are authorized for this dialogue.";
        return facts.stream().map(fact -> {
            String line = "- [" + fact.key() + "] " + fact.statement();
            if (!fact.description().isBlank()) line += " — " + fact.description();
            line += " (" + fact.scope().name().toLowerCase().replace('_', ' ') + ")";
            if (fact.directlyRelated()) line += " (directly related to this persona)";
            if (!fact.mayReveal()) line += " (know privately; do not reveal yet)";
            return line;
        }).reduce((left, right) -> left + "\n" + right).orElseThrow();
    }

    private String events(List<AuthorizedPromptContext.EventEntry> events) {
        if (events.isEmpty()) return "No timeline events are authorized for this dialogue.";
        return events.stream().map(event -> {
            String line = "- [" + event.key() + "] " + event.displayTime() + " " + event.title();
            if (!event.description().isBlank()) line += " — " + event.description();
            line += " (" + event.scope().name().toLowerCase().replace('_', ' ') + ")";
            if (event.concealed()) {
                line += "\n  PRIVATE INSTRUCTION: You know this event but must conceal it. Do not reveal the true "
                        + "event yet.";
                if (!event.coverStory().isBlank()) line += " Use this cover story: " + event.coverStory();
            }
            return line;
        }).reduce((left, right) -> left + "\n" + right).orElseThrow();
    }

    private String evidence(List<AuthorizedPromptContext.EvidenceEntry> evidence) {
        if (evidence.isEmpty()) return "No currently unlocked evidence is relevant to this turn.";
        return evidence.stream().map(this::evidence)
                .reduce((left, right) -> left + "\n\n" + right).orElseThrow();
    }

    private String evidence(AuthorizedPromptContext.EvidenceEntry evidence) {
        String header = "--- " + evidence.title() + " [" + evidence.key() + "] ---";
        return String.join("\n", List.of(header, evidence.description(), evidence.content())).trim();
    }

    private void add(List<String> sections, String heading, String content) {
        if (content != null && !content.isBlank()) sections.add("## " + heading + "\n" + content.trim());
    }

    public record RenderedPrompt(String instructions, List<LlmMessage> messages) {
        public RenderedPrompt {
            messages = List.copyOf(messages);
        }
    }
}
