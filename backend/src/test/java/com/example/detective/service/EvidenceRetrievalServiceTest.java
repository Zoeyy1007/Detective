package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.model.SessionEvidence;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.List;
import java.util.stream.IntStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EvidenceRetrievalServiceTest {
    private final SessionEvidenceRepository repository = mock(SessionEvidenceRepository.class);
    private final EvidenceRetrievalService service = new EvidenceRetrievalService(repository, new LlmProperties());

    @Test
    void ranksOnlyEvidenceDiscoveredInTheCurrentSession() {
        GameSession session = mock(GameSession.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        Evidence accessLog = evidence("access-log", "Terminal Access Log", "terminal entry", 2);
        Evidence note = evidence("note", "Personal Note", "unrelated text", 1);
        SessionEvidence noteLink = link(note);
        SessionEvidence accessLogLink = link(accessLog);
        when(repository.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(noteLink, accessLogLink));

        List<EvidenceRetrievalService.EvidenceMatch> result = service.retrieve(session, "terminal access");

        assertThat(result).extracting(EvidenceRetrievalService.EvidenceMatch::evidenceKey)
                .containsExactly("access-log");
    }

    @Test
    void broadQueriesReturnAtMostTwelveUnlockedRecordsInStableOrder() {
        GameSession session = mock(GameSession.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        List<SessionEvidence> unlocked = IntStream.range(0, 15)
                .mapToObj(index -> link(evidence(
                        "record-" + index, "Record " + index, "content", index
                )))
                .toList();
        when(repository.findAllByGameSession_IdOrderByDiscoveredAtAsc(sessionId)).thenReturn(unlocked);

        List<EvidenceRetrievalService.EvidenceMatch> result = service.retrieve(session, "compare everything");

        assertThat(result).hasSize(12);
        assertThat(result.getFirst().evidenceKey()).isEqualTo("record-0");
        assertThat(result.getLast().evidenceKey()).isEqualTo("record-11");
    }

    private SessionEvidence link(Evidence evidence) {
        SessionEvidence link = mock(SessionEvidence.class);
        when(link.getEvidence()).thenReturn(evidence);
        return link;
    }

    private Evidence evidence(String key, String title, String content, int sortOrder) {
        Evidence evidence = mock(Evidence.class);
        when(evidence.getKey()).thenReturn(key);
        when(evidence.getTitle()).thenReturn(title);
        when(evidence.getContentMarkdown()).thenReturn(content);
        when(evidence.getSortOrder()).thenReturn(sortOrder);
        return evidence;
    }
}
