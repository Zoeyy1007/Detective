package com.example.detective.repository;

import com.example.detective.model.SessionEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionEventRepository extends JpaRepository<SessionEvent, UUID> {
    List<SessionEvent> findAllByGameSession_IdOrderByOccurredAtAsc(UUID gameSessionId);

    boolean existsByGameSession_IdAndType(UUID gameSessionId, String type);
}
