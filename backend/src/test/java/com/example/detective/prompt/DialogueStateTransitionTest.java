package com.example.detective.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.exception.InvalidModelResponseException;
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

class DialogueStateTransitionTest {
    private final CharacterFactRepository characterFacts = mock(CharacterFactRepository.class);
    private final EventCharacterKnowledgeRepository eventKnowledge = mock(EventCharacterKnowledgeRepository.class);
    private final GameStateSnapshotFactory stateFactory = mock(GameStateSnapshotFactory.class);
    private final DisclosurePolicy policy = new DisclosurePolicy(
            characterFacts, eventKnowledge, stateFactory, new ConditionEvaluator()
    );

    @Test
    void lockedContentBecomesRevealableOnlyForTheCorrectConfrontation() {
        GameSession session = mock(GameSession.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        when(session.getId()).thenReturn(UUID.randomUUID());
        when(character.getId()).thenReturn(UUID.randomUUID());
        when(character.getKey()).thenReturn("witness");
        when(character.getType()).thenReturn("WITNESS");
        when(stateFactory.load(session)).thenReturn(new GameState(
                session, Set.of(), Set.of("access-log", "wrong-record"), Set.of()
        ));

        Fact fact = mock(Fact.class);
        when(fact.getKey()).thenReturn("access-admission");
        CharacterFact factKnowledge = mock(CharacterFact.class);
        when(factKnowledge.getFact()).thenReturn(fact);
        when(factKnowledge.isMayReveal()).thenReturn(true);
        when(factKnowledge.getRevealCondition()).thenReturn(Map.of(
                "type", "EVIDENCE_PRESENTED", "evidenceKey", "access-log"
        ));
        when(characterFacts.findAllByCharacter_Id(character.getId())).thenReturn(List.of(factKnowledge));

        TimelineEvent event = mock(TimelineEvent.class);
        when(event.getKey()).thenReturn("midnight-meeting");
        EventCharacterKnowledge eventKnowledgeLink = mock(EventCharacterKnowledge.class);
        when(eventKnowledgeLink.getEvent()).thenReturn(event);
        when(eventKnowledgeLink.isConcealed()).thenReturn(true);
        when(eventKnowledgeLink.getRevealCondition()).thenReturn(Map.of(
                "type", "EVIDENCE_PRESENTED", "evidenceKey", "access-log"
        ));
        when(eventKnowledge.findAllByCharacter_Id(character.getId())).thenReturn(List.of(eventKnowledgeLink));

        DisclosurePolicy.DisclosureDecision locked = policy.authorize(
                session, character, "What happened?", List.of()
        );
        DisclosurePolicy.DisclosureDecision wrongConfrontation = policy.authorize(
                session, character, "Explain this.", List.of("wrong-record")
        );
        DisclosurePolicy.DisclosureDecision revealable = policy.authorize(
                session, character, "Explain this access log.", List.of("access-log")
        );

        assertThat(locked.revealableFactKeys()).isEmpty();
        assertThat(wrongConfrontation.revealableFactKeys()).isEmpty();
        assertThat(wrongConfrontation.revealableEventKeys()).isEmpty();
        assertThat(revealable.revealableFactKeys()).containsExactly("access-admission");
        assertThat(revealable.revealableEventKeys()).containsExactly("midnight-meeting");
    }

    @Test
    void disclosureBookkeepingCannotAdvanceBeforeContentIsRevealable() {
        DialogueResponseContract.DialogueResponse disclosure = DialogueResponseContract.parse(Map.of(
                "reply", "I used the terminal after midnight.",
                "facts", List.of("access-admission"),
                "referencedSourceIds", List.of("access-log"),
                "intent", "ADMIT",
                "memoryDelta", Map.of(
                        "speakerStatements", List.of("I admitted using the terminal."),
                        "openQuestions", List.of(),
                        "discussedTopics", List.of("access log")
                )
        ), "fallback");

        assertThatThrownBy(() -> disclosure.validate(Set.of(), Set.of("wrong-record")))
                .isInstanceOf(InvalidModelResponseException.class);
        assertThat(disclosure.validate(Set.of("access-admission"), Set.of("access-log")).facts())
                .containsExactly("access-admission");
    }
}
