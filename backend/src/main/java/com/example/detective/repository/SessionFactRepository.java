package com.example.detective.repository;

import com.example.detective.model.SessionFact;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionFactRepository extends JpaRepository<SessionFact, UUID> {
    List<SessionFact> findAllByGameSession_IdOrderByDiscoveredAtAsc(UUID gameSessionId);

    boolean existsByGameSession_IdAndFact_Id(UUID gameSessionId, UUID factId);
}
