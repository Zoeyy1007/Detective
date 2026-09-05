package com.example.detective.service;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class EvidenceRetrievalService {
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final int resultLimit;
    private final int broadResultLimit;

    public EvidenceRetrievalService(
            SessionEvidenceRepository sessionEvidenceRepository,
            LlmProperties properties
    ) {
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.resultLimit = Math.max(1, properties.getEvidenceResultLimit());
        this.broadResultLimit = Math.max(resultLimit, properties.getBroadEvidenceResultLimit());
    }

    public List<EvidenceMatch> retrieve(GameSession session, String query) {
        Set<String> terms = RetrievalQuery.terms(query);
        boolean broad = RetrievalQuery.broad(query);
        return sessionEvidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()).stream()
                .map(item -> Map.entry(item.getEvidence(), score(item.getEvidence(), terms, query)))
                .filter(item -> broad || item.getValue() > 0)
                .sorted(Map.Entry.<Evidence, Integer>comparingByValue().reversed()
                        .thenComparing(item -> item.getKey().getSortOrder()))
                .limit(broad ? broadResultLimit : resultLimit)
                .map(item -> new EvidenceMatch(item.getKey().getKey(), item.getValue()))
                .toList();
    }

    private int score(Evidence evidence, Set<String> terms, String query) {
        String title = RetrievalQuery.normalize(evidence.getTitle());
        String content = RetrievalQuery.normalize(evidence.getContentMarkdown());
        int score = terms.stream()
                .mapToInt(term -> (title.contains(term) ? 10 : 0) + (content.contains(term) ? 2 : 0))
                .sum();
        if (RetrievalQuery.normalize(query).contains(RetrievalQuery.normalize(evidence.getKey()))) score += 100;
        return score;
    }

    public record EvidenceMatch(String evidenceKey, int score) {
    }
}
