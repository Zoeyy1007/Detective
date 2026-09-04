package com.example.detective.repository;

import com.example.detective.model.ConversationPresentedEvidence;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationPresentedEvidenceRepository
        extends JpaRepository<ConversationPresentedEvidence, UUID> {
    List<ConversationPresentedEvidence> findAllByConversation_IdOrderByCreatedAtAsc(UUID conversationId);

    boolean existsByConversation_IdAndEvidence_Id(UUID conversationId, UUID evidenceId);
}
