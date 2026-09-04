package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationPresentedEvidence;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.model.SessionEvidence;
import com.example.detective.repository.ConversationPresentedEvidenceRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PresentedEvidenceServiceTest {
    private final SessionEvidenceRepository sessionEvidence = mock(SessionEvidenceRepository.class);
    private final ConversationPresentedEvidenceRepository presentedEvidence =
            mock(ConversationPresentedEvidenceRepository.class);
    private final PresentedEvidenceService service = new PresentedEvidenceService(
            sessionEvidence, presentedEvidence
    );

    @Test
    void combinesCurrentEvidenceWithWhatThisCharacterWasShownEarlier() {
        GameSession session = identified(GameSession.class);
        Conversation conversation = identified(Conversation.class);
        Evidence earlier = evidence("earlier-record");
        Evidence current = evidence("access-log");
        SessionEvidence unlocked = mock(SessionEvidence.class);
        when(unlocked.getEvidence()).thenReturn(current);
        ConversationPresentedEvidence priorPresentation = mock(ConversationPresentedEvidence.class);
        when(priorPresentation.getEvidence()).thenReturn(earlier);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()))
                .thenReturn(List.of(unlocked));
        when(presentedEvidence.findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId()))
                .thenReturn(List.of(priorPresentation));

        PresentedEvidenceService.PresentationContext context = service.prepare(
                session, conversation, " ACCESS-LOG "
        );

        assertThat(context.currentEvidence()).isSameAs(current);
        assertThat(context.previouslyPresentedEvidence()).containsExactly(earlier);
        assertThat(context.allPresentedEvidence()).containsExactly(earlier, current);
        assertThat(context.allPresentedReferences())
                .contains(earlier.getKey(), earlier.getId().toString(), current.getKey(), current.getId().toString());
        assertThat(context.currentPresentedReferences()).containsExactlyInAnyOrder(
                current.getKey(), current.getId().toString()
        );
    }

    @Test
    void rejectsEvidenceThatIsNotDiscoveredInThisSession() {
        GameSession session = identified(GameSession.class);
        Conversation conversation = identified(Conversation.class);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(session.getId()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.prepare(session, conversation, "locked-record"))
                .isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("locked-record");
    }

    @Test
    void recordsOnlyTheFirstPresentationInAConversation() {
        Conversation conversation = identified(Conversation.class);
        Evidence evidence = evidence("access-log");
        Message message = mock(Message.class);
        when(presentedEvidence.existsByConversation_IdAndEvidence_Id(
                conversation.getId(), evidence.getId()
        )).thenReturn(false, true);

        service.record(conversation, evidence, message);
        service.record(conversation, evidence, message);

        ArgumentCaptor<ConversationPresentedEvidence> captor =
                ArgumentCaptor.forClass(ConversationPresentedEvidence.class);
        verify(presentedEvidence).save(captor.capture());
        assertThat(captor.getValue().getConversation()).isSameAs(conversation);
        assertThat(captor.getValue().getEvidence()).isSameAs(evidence);
        assertThat(captor.getValue().getFirstPresentedMessage()).isSameAs(message);
    }

    @Test
    void doesNotRecordWhenNoEvidenceWasSelected() {
        service.record(mock(Conversation.class), null, mock(Message.class));

        verify(presentedEvidence, never()).save(org.mockito.ArgumentMatchers.any());
    }

    private Evidence evidence(String key) {
        Evidence evidence = identified(Evidence.class);
        when(evidence.getKey()).thenReturn(key);
        return evidence;
    }

    private <T extends com.example.detective.model.BaseEntity> T identified(Class<T> type) {
        T entity = mock(type);
        when(entity.getId()).thenReturn(UUID.randomUUID());
        return entity;
    }
}
