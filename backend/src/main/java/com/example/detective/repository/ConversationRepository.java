package com.example.detective.repository;

import com.example.detective.model.Conversation;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {
    Optional<Conversation> findByGameSession_IdAndCharacter_Id(UUID gameSessionId, UUID characterId);

    List<Conversation> findAllByGameSession_IdOrderByStartedAtAsc(UUID gameSessionId);
}
