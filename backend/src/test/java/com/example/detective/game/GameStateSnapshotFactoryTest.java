package com.example.detective.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.model.Evidence;
import com.example.detective.model.Fact;
import com.example.detective.model.GameSession;
import com.example.detective.model.SessionEvent;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GameStateSnapshotFactoryTest {
    @Test
    void loadsSessionScopedFactsEvidenceAndEvents() {
        SessionFactRepository facts = mock(SessionFactRepository.class);
        SessionEvidenceRepository evidence = mock(SessionEvidenceRepository.class);
        SessionEventRepository events = mock(SessionEventRepository.class);
        GameStateSnapshotFactory factory = new GameStateSnapshotFactory(facts, evidence, events);
        GameSession session = mock(GameSession.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);

        Fact fact = mock(Fact.class);
        UUID factId = UUID.randomUUID();
        when(fact.getId()).thenReturn(factId);
        when(fact.getKey()).thenReturn("known-fact");
        SessionFact factLink = mock(SessionFact.class);
        when(factLink.getFact()).thenReturn(fact);

        Evidence record = mock(Evidence.class);
        UUID evidenceId = UUID.randomUUID();
        when(record.getId()).thenReturn(evidenceId);
        when(record.getKey()).thenReturn("known-evidence");
        SessionEvidence evidenceLink = mock(SessionEvidence.class);
        when(evidenceLink.getEvidence()).thenReturn(record);

        SessionEvent event = mock(SessionEvent.class);
        when(event.getType()).thenReturn("SEARCH_COMPLETED");
        when(facts.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId)).thenReturn(List.of(factLink));
        when(evidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId)).thenReturn(List.of(evidenceLink));
        when(events.findAllByGameSession_IdOrderByOccurredAtAsc(sessionId)).thenReturn(List.of(event));

        GameState state = factory.load(session);

        assertThat(state.factKeys()).containsExactlyInAnyOrder("known-fact", factId.toString());
        assertThat(state.evidenceKeys()).containsExactlyInAnyOrder("known-evidence", evidenceId.toString());
        assertThat(state.eventTypes()).containsExactly("SEARCH_COMPLETED");
    }
}
