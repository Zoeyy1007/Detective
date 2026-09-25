package com.example.detective.prompt;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CaseAssistantPromptRenderer {
    PromptRenderer.RenderedPrompt render(
            String platformPolicy,
            String caseAssistantPolicy,
            AuthorizedPromptContext.CaseAssistantContext context
    ) {
        List<String> sections = new ArrayList<>();
        PromptSectionFormatter.add(sections, "Platform dialogue policy", platformPolicy);
        PromptSectionFormatter.add(sections, "Case Assistant dialogue policy", caseAssistantPolicy);
        PromptSectionFormatter.add(sections, "Story dialogue instructions", context.storyInstructions());
        PromptSectionFormatter.add(sections, "World context", PromptSectionFormatter.worldContext(context.worldContext()));
        PromptSectionFormatter.add(sections, "Initial public case facts", context.initialPublicFacts());
        PromptSectionFormatter.add(sections, "Assigned assistant role", PromptSectionFormatter.persona(context.persona()));
        PromptSectionFormatter.add(sections, "Known normalized facts", PromptSectionFormatter.facts(context.facts()));
        PromptSectionFormatter.add(sections, "Known timeline events", PromptSectionFormatter.events(context.events()));
        if (!context.presentedEvidence().isEmpty()) {
            PromptSectionFormatter.add(sections, "Evidence explicitly presented by the player",
                    PromptSectionFormatter.evidence(context.presentedEvidence()));
        }
        if (!context.previouslyPresentedEvidence().isEmpty()) {
            PromptSectionFormatter.add(sections, "Evidence previously discussed with you",
                    PromptSectionFormatter.evidence(context.previouslyPresentedEvidence()));
        }
        PromptSectionFormatter.add(sections, "Retrieved currently unlocked evidence",
                PromptSectionFormatter.evidence(context.retrievedEvidence()));
        PromptSectionFormatter.add(sections, "Retrieved witness exchanges", interviews(context.interviewExcerpts()));
        PromptSectionFormatter.add(sections, "Conversation memory", PromptSectionFormatter.memory(context.conversationMemory()));
        PromptSectionFormatter.add(sections, "Response bookkeeping", PromptSectionFormatter.responseBookkeeping());
        return new PromptRenderer.RenderedPrompt(String.join("\n\n", sections), context.recentMessages());
    }

    private String interviews(List<AuthorizedPromptContext.InterviewExcerpt> excerpts) {
        if (excerpts.isEmpty()) return "No witness exchange is relevant to this turn.";
        return excerpts.stream().map(item -> "- [message " + item.messageId() + "; " + item.sourceType()
                        + "; " + item.characterName() + " / " + item.characterKey() + "] " + item.content())
                .reduce((left, right) -> left + "\n" + right).orElseThrow();
    }
}
