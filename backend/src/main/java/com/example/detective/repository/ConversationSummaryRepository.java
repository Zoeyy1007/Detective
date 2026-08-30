package com.example.detective.repository;

import com.example.detective.model.ConversationSummary;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationSummaryRepository extends JpaRepository<ConversationSummary, UUID> {
    Optional<ConversationSummary> findFirstByConversation_IdOrderByCreatedAtDesc(UUID conversationId);
}
