package com.example.detective.prompt;

import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameEvent;
import com.example.detective.game.GameState;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.GameSession;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class DisclosurePolicy {
    private final CharacterFactRepository characterFactRepository;
    private final EventCharacterKnowledgeRepository eventKnowledgeRepository;
    private final GameStateSnapshotFactory stateFactory;
    private final ConditionEvaluator conditionEvaluator;

    public DisclosurePolicy(
            CharacterFactRepository characterFactRepository,
            EventCharacterKnowledgeRepository eventKnowledgeRepository,
            GameStateSnapshotFactory stateFactory,
            ConditionEvaluator conditionEvaluator
    ) {
        this.characterFactRepository = characterFactRepository;
        this.eventKnowledgeRepository = eventKnowledgeRepository;
        this.stateFactory = stateFactory;
        this.conditionEvaluator = conditionEvaluator;
    }

    public DisclosureDecision authorize(
            GameSession session,
            DetectiveCharacter character,
            String playerMessage,
            Iterable<String> presentedEvidenceReferences
    ) {
        Set<String> presentedReferences = new LinkedHashSet<>();
        presentedEvidenceReferences.forEach(presentedReferences::add);
        GameEvent event = messageEvent(character, playerMessage, presentedReferences);
        GameState state = stateFactory.load(session);
        Set<String> revealableFactKeys = new LinkedHashSet<>();
        Set<String> revealableEventKeys = new LinkedHashSet<>();
        if (DialogueMode.forCharacter(character) == DialogueMode.CHARACTER) {
            for (CharacterFact fact : characterFactRepository.findAllByCharacter_Id(character.getId())) {
                if (canReveal(fact, state, event)) revealableFactKeys.add(fact.getFact().getKey());
            }
            for (EventCharacterKnowledge knowledge : eventKnowledgeRepository.findAllByCharacter_Id(character.getId())) {
                if (canReveal(knowledge, state, event)) revealableEventKeys.add(knowledge.getEvent().getKey());
            }
        }
        return new DisclosureDecision(
                revealableFactKeys, revealableEventKeys
        );
    }

    private boolean canReveal(CharacterFact fact, GameState state, GameEvent event) {
        if (!fact.isMayReveal()) return false;
        Map<String, Object> condition = fact.getRevealCondition();
        return condition.isEmpty() || conditionEvaluator.matches(condition, state, event);
    }

    private boolean canReveal(EventCharacterKnowledge knowledge, GameState state, GameEvent event) {
        if (!knowledge.isConcealed()) return true;
        Map<String, Object> condition = knowledge.getRevealCondition();
        return !condition.isEmpty() && conditionEvaluator.matches(condition, state, event);
    }

    public static GameEvent messageEvent(
            DetectiveCharacter character, String playerMessage, Iterable<String> presentedEvidenceReferences
    ) {
        List<String> references = new ArrayList<>();
        presentedEvidenceReferences.forEach(references::add);
        return new GameEvent(
                "PROCESS_MESSAGE", character.getKey(), playerMessage,
                Map.of("presentedEvidence", List.copyOf(references))
        );
    }

    public record DisclosureDecision(
            Set<String> revealableFactKeys,
            Set<String> revealableEventKeys
    ) {
        public DisclosureDecision {
            revealableFactKeys = Set.copyOf(revealableFactKeys);
            revealableEventKeys = Set.copyOf(revealableEventKeys);
        }
    }
}
