package com.example.detective.game;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.detective.model.GameSession;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ConditionEvaluatorTest {
    private final ConditionEvaluator evaluator = new ConditionEvaluator();

    @Test
    void evaluatesBooleanTreesAndMessageConditions() {
        Map<String, Object> condition = Map.of(
                "type", "AND",
                "conditions", List.of(
                        Map.of("type", "MESSAGE_CONTAINS_ANY", "keywords", List.of("autopsy", "medical examiner")),
                        Map.of("type", "NOT", "condition", Map.of("type", "GAME_STATUS", "status", "SOLVED"))
                )
        );
        GameSession session = Mockito.mock(GameSession.class);
        Mockito.when(session.getStatus()).thenReturn("ACTIVE");
        GameState state = new GameState(session, Set.of(), Set.of(), Set.of());

        assertTrue(evaluator.matches(
                condition, state, GameEvent.command("PROCESS_MESSAGE", "case-assistant", "Show the AUTOPSY")
        ));
        assertFalse(evaluator.matches(
                condition, state, GameEvent.command("OPEN_CHARACTER", "case-assistant", "autopsy")
        ));
    }

    @Test
    void evaluatesPersistedFactsEvidenceEventsAndState() {
        GameSession session = Mockito.mock(GameSession.class);
        Mockito.when(session.getStateValue("alarmRaised")).thenReturn(true);
        GameState state = new GameState(
                session, Set.of("copied-key"), Set.of("receipt"), Set.of("SEARCH_COMPLETED")
        );

        assertTrue(evaluator.matches(Map.of("type", "FACT_DISCOVERED", "factKey", "copied-key"), state,
                GameEvent.command("PROCESS_MESSAGE", "alice", "key")));
        assertTrue(evaluator.matches(Map.of("type", "EVIDENCE_DISCOVERED", "evidenceKey", "receipt"), state,
                GameEvent.command("PROCESS_MESSAGE", "alice", "key")));
        assertTrue(evaluator.matches(Map.of("type", "EVENT_OCCURRED", "eventType", "SEARCH_COMPLETED"), state,
                GameEvent.command("PROCESS_MESSAGE", "alice", "key")));
        assertTrue(evaluator.matches(Map.of("type", "STATE_EQUALS", "key", "alarmRaised", "value", true), state,
                GameEvent.command("PROCESS_MESSAGE", "alice", "key")));
        assertTrue(evaluator.matches(
                Map.of("type", "EVIDENCE_PRESENTED", "evidenceKey", "receipt"), state,
                new GameEvent(
                        "PROCESS_MESSAGE", "alice", "Explain this",
                        Map.of("presentedEvidence", List.of("receipt"))
                )
        ));
        assertFalse(evaluator.matches(
                Map.of("type", "EVIDENCE_PRESENTED", "evidenceKey", "receipt"), state,
                GameEvent.command("PROCESS_MESSAGE", "alice", "I mention the receipt")
        ));
    }

    @Test
    void validatesOnlySupportedConditionTrees() {
        assertTrue(evaluator.isSupported(Map.of("type", "OR", "conditions", List.of(
                Map.of("type", "CHARACTER_OPENED", "characterKey", "alice"),
                Map.of("type", "FACT_DISCOVERED", "factKey", "copied-key"),
                Map.of("type", "EVIDENCE_PRESENTED", "evidenceKey", "receipt")
        ))));
        assertFalse(evaluator.isSupported(Map.of("type", "RUN_ARBITRARY_JAVA")));
        assertFalse(evaluator.isSupported(Map.of("type", "EVIDENCE_PRESENTED")));
        assertFalse(evaluator.isSupported(Map.of("type", "MESSAGE_CONTAINS_ANY", "keywords", List.of())));
        assertFalse(evaluator.isSupported(Map.of("type", "AND", "conditions", List.of(
                Map.of("type", "ALWAYS"), "not-a-condition"
        ))));
        assertFalse(evaluator.isSupported(Map.of("type", "NOT")));
    }
}
