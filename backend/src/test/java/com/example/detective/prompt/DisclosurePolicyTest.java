package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.game.ConditionEvaluator;
import com.example.detective.game.GameState;
import com.example.detective.game.GameStateSnapshotFactory;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.TimelineEvent;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DisclosurePolicyTest {
    private final CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
    private final EventCharacterKnowledgeRepository eventKnowledge = mock(EventCharacterKnowledgeRepository.class);
    private final GameStateSnapshotFactory stateFactory = mock(GameStateSnapshotFactory.class);
    private final DisclosurePolicy policy = new DisclosurePolicy(
            characterFacts, eventKnowledge, stateFactory, new ConditionEvaluator()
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

        UUID evidenceId = UUID.randomUUID();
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
        TimelineEvent event = mock(TimelineEvent.class);
        when(event.getKey()).thenReturn("secret-meeting");
        EventCharacterKnowledge concealed = mock(EventCharacterKnowledge.class);
        when(concealed.getEvent()).thenReturn(event);
        when(concealed.isConcealed()).thenReturn(true);
        when(concealed.getRevealCondition()).thenReturn(Map.of(
                "type", "EVIDENCE_PRESENTED", "evidenceKey", "access-log"
        ));
        when(eventKnowledge.findAllByCharacter_Id(characterId)).thenReturn(List.of(concealed));

        DisclosurePolicy.DisclosureDecision locked = policy.authorize(
                session, character, "What happened?", List.of()
        );
        DisclosurePolicy.DisclosureDecision decision = policy.authorize(
                session, character, "Explain this access log", List.of("access-log", evidenceId.toString())
        );

        assertThat(locked.revealableFactKeys()).isEmpty();
        assertThat(locked.revealableEventKeys()).isEmpty();
        assertThat(decision.revealableFactKeys()).containsExactly("matching");
        assertThat(decision.revealableEventKeys()).containsExactly("secret-meeting");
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
