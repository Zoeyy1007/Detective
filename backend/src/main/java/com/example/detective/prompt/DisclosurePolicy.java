package com.example.detective.prompt;

import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameEvent;
import com.example.detective.game.GameState;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class DisclosurePolicy {
    private final CharacterFactRepository characterFactRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final GameStateSnapshotFactory stateFactory;
    private final ConditionEvaluator conditionEvaluator;

    public DisclosurePolicy(
            CharacterFactRepository characterFactRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            GameStateSnapshotFactory stateFactory,
            ConditionEvaluator conditionEvaluator
    ) {
        this.characterFactRepository = characterFactRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.stateFactory = stateFactory;
        this.conditionEvaluator = conditionEvaluator;
    }

    public DisclosureDecision authorize(
            GameSession session,
            DetectiveCharacter character,
            String playerMessage,
            List<String> requestedEvidenceKeys
    ) {
        List<Evidence> presentedEvidence = resolvePresentedEvidence(session, requestedEvidenceKeys);
        Set<String> presentedReferences = new LinkedHashSet<>();
        for (Evidence evidence : presentedEvidence) {
            presentedReferences.add(evidence.getKey());
            presentedReferences.add(evidence.getId().toString());
        }
        GameEvent event = messageEvent(character, playerMessage, presentedReferences);
        GameState state = stateFactory.load(session);
        Set<String> revealableFactKeys = new LinkedHashSet<>();
        if (DialogueMode.forCharacter(character) == DialogueMode.CHARACTER) {
            for (CharacterFact fact : characterFactRepository.findAllByCharacter_Id(character.getId())) {
                if (canReveal(fact, state, event)) revealableFactKeys.add(fact.getFact().getKey());
            }
        }
        return new DisclosureDecision(presentedEvidence, revealableFactKeys, presentedReferences);
    }

    private boolean canReveal(CharacterFact fact, GameState state, GameEvent event) {
        if (!fact.isMayReveal()) return false;
        Map<String, Object> condition = fact.getRevealCondition();
        return condition.isEmpty() || conditionEvaluator.matches(condition, state, event);
    }

    private List<Evidence> resolvePresentedEvidence(GameSession session, List<String> requestedEvidenceKeys) {
        if (requestedEvidenceKeys == null || requestedEvidenceKeys.isEmpty()) return List.of();
        Map<String, Evidence> unlockedByKey = new LinkedHashMap<>();
        sessionEvidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId())
                .forEach(item -> unlockedByKey.put(
                        item.getEvidence().getKey().toLowerCase(Locale.ROOT), item.getEvidence()
                ));
        List<Evidence> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String requestedKey : requestedEvidenceKeys) {
            String normalized = requestedKey.trim().toLowerCase(Locale.ROOT);
            if (!seen.add(normalized)) continue;
            Evidence evidence = unlockedByKey.get(normalized);
            if (evidence == null) {
                throw new InvalidGameCommandException(
                        "Evidence is not unlocked in this game session: " + requestedKey
                );
            }
            result.add(evidence);
        }
        return List.copyOf(result);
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
            List<Evidence> presentedEvidence,
            Set<String> revealableFactKeys,
            Set<String> presentedEvidenceReferences
    ) {
        public DisclosureDecision {
            presentedEvidence = List.copyOf(presentedEvidence);
            revealableFactKeys = Set.copyOf(revealableFactKeys);
            presentedEvidenceReferences = Set.copyOf(presentedEvidenceReferences);
        }
    }
}
