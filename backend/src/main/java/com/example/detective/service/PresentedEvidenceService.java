package com.example.detective.service;

import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationPresentedEvidence;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.repository.ConversationPresentedEvidenceRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class PresentedEvidenceService {
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final ConversationPresentedEvidenceRepository presentedEvidenceRepository;

    public PresentedEvidenceService(
            SessionEvidenceRepository sessionEvidenceRepository,
            ConversationPresentedEvidenceRepository presentedEvidenceRepository
    ) {
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.presentedEvidenceRepository = presentedEvidenceRepository;
    }

    public PresentationContext prepare(
            GameSession session, Conversation conversation, String requestedEvidenceKey
    ) {
        Evidence current = resolveUnlockedEvidence(session, requestedEvidenceKey);
        List<Evidence> previous = presentedEvidenceRepository
                .findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId()).stream()
                .map(ConversationPresentedEvidence::getEvidence)
                .filter(evidence -> current == null || !evidence.getId().equals(current.getId()))
                .toList();
        List<Evidence> all = new ArrayList<>(previous);
        if (current != null) all.add(current);
        return new PresentationContext(current, previous, all, references(all), references(current));
    }

    public void record(Conversation conversation, Evidence evidence, Message playerMessage) {
        if (evidence == null || presentedEvidenceRepository
                .existsByConversation_IdAndEvidence_Id(conversation.getId(), evidence.getId())) {
            return;
        }
        presentedEvidenceRepository.save(new ConversationPresentedEvidence(
                conversation, evidence, playerMessage
        ));
    }

    private Evidence resolveUnlockedEvidence(GameSession session, String requestedEvidenceKey) {
        if (requestedEvidenceKey == null || requestedEvidenceKey.isBlank()) return null;
        String requested = requestedEvidenceKey.trim().toLowerCase(Locale.ROOT);
        Map<String, Evidence> unlockedByKey = new LinkedHashMap<>();
        sessionEvidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId())
                .forEach(item -> unlockedByKey.put(
                        item.getEvidence().getKey().toLowerCase(Locale.ROOT), item.getEvidence()
                ));
        Evidence evidence = unlockedByKey.get(requested);
        if (evidence == null) {
            throw new InvalidGameCommandException(
                    "Evidence is not unlocked in this game session: " + requestedEvidenceKey
            );
        }
        return evidence;
    }

    private Set<String> references(Evidence evidence) {
        return evidence == null ? Set.of() : references(List.of(evidence));
    }

    private Set<String> references(List<Evidence> evidence) {
        Set<String> references = new LinkedHashSet<>();
        for (Evidence item : evidence) {
            references.add(item.getKey());
            references.add(item.getId().toString());
        }
        return Set.copyOf(references);
    }

    public record PresentationContext(
            Evidence currentEvidence,
            List<Evidence> previouslyPresentedEvidence,
            List<Evidence> allPresentedEvidence,
            Set<String> allPresentedReferences,
            Set<String> currentPresentedReferences
    ) {
        public PresentationContext {
            previouslyPresentedEvidence = List.copyOf(previouslyPresentedEvidence);
            allPresentedEvidence = List.copyOf(allPresentedEvidence);
            allPresentedReferences = Set.copyOf(allPresentedReferences);
            currentPresentedReferences = Set.copyOf(currentPresentedReferences);
        }
    }
}
