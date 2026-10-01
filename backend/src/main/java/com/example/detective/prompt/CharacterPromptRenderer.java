package com.example.detective.prompt;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CharacterPromptRenderer {
    PromptRenderer.RenderedPrompt render(
            String platformPolicy,
            String characterPolicy,
            AuthorizedPromptContext.CharacterContext context
    ) {
        List<String> sections = new ArrayList<>();
        PromptSectionFormatter.add(sections, "Platform dialogue policy", platformPolicy);
        PromptSectionFormatter.add(sections, "Witness dialogue policy", characterPolicy);
        PromptSectionFormatter.add(sections, "Story dialogue instructions", context.storyInstructions());
        PromptSectionFormatter.add(sections, "World context", PromptSectionFormatter.worldContext(context.worldContext()));
        PromptSectionFormatter.add(sections, "Initial public case facts", context.initialPublicFacts());
        PromptSectionFormatter.add(sections, "Assigned persona", PromptSectionFormatter.persona(context.persona()));
        PromptSectionFormatter.add(sections, "Authorized normalized facts", PromptSectionFormatter.facts(context.facts()));
        PromptSectionFormatter.add(sections, "Authorized timeline events", PromptSectionFormatter.events(context.events()));
        PromptSectionFormatter.add(sections, "Your relationships", PromptSectionFormatter.relationships(context.relationships()));
        if (context.priorStatement() != null) {
            PromptSectionFormatter.add(sections, "Your prior on-record statement",
                    PromptSectionFormatter.evidence(context.priorStatement()));
        }
        addPresentedEvidence(sections, context.presentedEvidence(), context.previouslyPresentedEvidence());
        PromptSectionFormatter.add(sections, "Conversation memory", PromptSectionFormatter.memory(context.conversationMemory()));
        PromptSectionFormatter.add(sections, "Response bookkeeping", PromptSectionFormatter.responseBookkeeping());
        return new PromptRenderer.RenderedPrompt(String.join("\n\n", sections), context.recentMessages());
    }

    private void addPresentedEvidence(
            List<String> sections,
            List<AuthorizedPromptContext.EvidenceEntry> current,
            List<AuthorizedPromptContext.EvidenceEntry> previous
    ) {
        if (!current.isEmpty()) {
            PromptSectionFormatter.add(sections, "Evidence explicitly presented by the player",
                    "The player explicitly showed these unlocked records in this turn. React only to what they "
                            + "establish.\n\n" + PromptSectionFormatter.evidence(current));
        }
        if (!previous.isEmpty()) {
            PromptSectionFormatter.add(sections, "Evidence previously shown to you",
                    "You have already seen these records in this interview.\n\n"
                            + PromptSectionFormatter.evidence(previous));
        }
    }
}
