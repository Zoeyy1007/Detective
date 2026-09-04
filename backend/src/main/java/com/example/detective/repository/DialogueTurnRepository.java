package com.example.detective.repository;

import com.example.detective.model.DialogueTurn;
import com.example.detective.model.DialogueTurnStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DialogueTurnRepository extends JpaRepository<DialogueTurn, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DialogueTurn> findByGameSession_IdAndClientTurnId(UUID gameSessionId, UUID clientTurnId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DialogueTurn> findFirstByGameSession_IdAndStatus(UUID gameSessionId, DialogueTurnStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select turn from DialogueTurn turn where turn.id = :id")
    Optional<DialogueTurn> findByIdForUpdate(@Param("id") UUID id);
}
