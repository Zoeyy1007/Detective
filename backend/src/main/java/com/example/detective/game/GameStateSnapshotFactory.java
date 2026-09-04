package com.example.detective.game;

import com.example.detective.model.GameSession;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Builds the runtime condition-evaluation view of one player's current game session.
 * This is separate from the creator-authored {@code GameStateDefinition} tree: it does not
 * construct, order, or navigate story states, and only collects session facts, evidence,
 * and events needed by rules and dialogue disclosure conditions.
 */
@Component
public class GameStateSnapshotFactory {
    private final SessionFactRepository factRepository;
    private final SessionEvidenceRepository evidenceRepository;
    private final SessionEventRepository eventRepository;

    public GameStateSnapshotFactory(
            SessionFactRepository factRepository,
            SessionEvidenceRepository evidenceRepository,
            SessionEventRepository eventRepository
    ) {
        this.factRepository = factRepository;
        this.evidenceRepository = evidenceRepository;
        this.eventRepository = eventRepository;
    }

    public GameState load(GameSession session) {
        Set<String> facts = new HashSet<>();
        factRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).forEach(item -> {
            facts.add(item.getFact().getKey());
            facts.add(item.getFact().getId().toString());
        });
        Set<String> evidence = new HashSet<>();
        evidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).forEach(item -> {
            evidence.add(item.getEvidence().getKey());
            evidence.add(item.getEvidence().getId().toString());
        });
        Set<String> events = new HashSet<>();
        eventRepository.findAllByGameSession_IdOrderByOccurredAtAsc(session.getId())
                .forEach(item -> events.add(item.getType()));
        return new GameState(session, Set.copyOf(facts), Set.copyOf(evidence), Set.copyOf(events));
    }
}
