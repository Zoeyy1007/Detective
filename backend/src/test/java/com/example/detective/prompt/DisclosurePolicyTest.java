package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameState;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.SessionEvidence;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DisclosurePolicyTest {
    private final CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
    private final SessionEvidenceRepository sessionEvidence = mock(SessionEvidenceRepository.class);
    private final GameStateSnapshotFactory stateFactory = mock(GameStateSnapshotFactory.class);
    private final DisclosurePolicy policy = new DisclosurePolicy(
            characterFacts, sessionEvidence, stateFactory, new ConditionEvaluator()
    );

    @Test
    void revealsOnlyFactsWhoseTurnConditionMatches() {
        GameSession session = mock(GameSession.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        UUID sessionId = UUID.randomUUID();
        UUID characterId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        when(character.getId()).thenReturn(characterId);
        when(character.getKey()).thenReturn("witness");
        when(character.getType()).thenReturn("WITNESS");

        Evidence evidence = mock(Evidence.class);
        UUID evidenceId = UUID.randomUUID();
        when(evidence.getId()).thenReturn(evidenceId);
        when(evidence.getKey()).thenReturn("access-log");
        SessionEvidence unlocked = mock(SessionEvidence.class);
        when(unlocked.getEvidence()).thenReturn(evidence);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(unlocked));
        when(stateFactory.load(session)).thenReturn(new GameState(
                session, Set.of(), Set.of("access-log", evidenceId.toString()), Set.of()
        ));

        CharacterFact matching = characterFact(
                "matching", true, Map.of("type", "EVIDENCE_PRESENTED", "evidenceKey", "access-log")
        );
        CharacterFact waiting = characterFact(
                "waiting", true, Map.of("type", "MESSAGE_CONTAINS_ANY", "keywords", List.of("confess"))
        );
        CharacterFact blocked = characterFact("blocked", false, Map.of("type", "ALWAYS"));
        when(characterFacts.findAllByCharacter_Id(characterId)).thenReturn(List.of(matching, waiting, blocked));

        DisclosurePolicy.DisclosureDecision decision = policy.authorize(
                session, character, "Explain this access log", List.of("access-log")
        );

        assertThat(decision.presentedEvidence()).containsExactly(evidence);
        assertThat(decision.revealableFactKeys()).containsExactly("matching");
        assertThat(decision.presentedEvidenceReferences()).contains("access-log", evidenceId.toString());
    }

    @Test
    void rejectsEvidenceThatIsNotUnlockedInThisSession() {
        GameSession session = mock(GameSession.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId)).thenReturn(List.of());

        assertThatThrownBy(() -> policy.authorize(session, character, "Look at this", List.of("locked-record")))
                .isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("locked-record");
    }

    private CharacterFact characterFact(
            String factKey, boolean mayReveal, Map<String, Object> revealCondition
    ) {
        Fact fact = mock(Fact.class);
        when(fact.getKey()).thenReturn(factKey);
        CharacterFact link = mock(CharacterFact.class);
        when(link.getFact()).thenReturn(fact);
        when(link.isMayReveal()).thenReturn(mayReveal);
        when(link.getRevealCondition()).thenReturn(revealCondition);
        return link;
    }
}
