package com.example.detective.repository;

import com.example.detective.model.SessionEvidence;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionEvidenceRepository extends JpaRepository<SessionEvidence, UUID> {
    List<SessionEvidence> findAllByGameSession_IdOrderByDiscoveredAtAsc(UUID gameSessionId);

    boolean existsByGameSession_IdAndEvidence_Id(UUID gameSessionId, UUID evidenceId);

    long countByGameSession_Id(UUID gameSessionId);
}
