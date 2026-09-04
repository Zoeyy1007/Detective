package com.example.detective.repository;

import com.example.detective.model.Message;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findTop12ByConversation_IdOrderByCreatedAtDesc(UUID conversationId);

    List<Message> findAllByConversation_IdOrderByCreatedAtAsc(UUID conversationId);

    Optional<Message> findFirstByConversation_IdOrderByCreatedAtDesc(UUID conversationId);

    long countByConversation_Id(UUID conversationId);
}
