package com.example.detective.repository;

import com.example.detective.model.GameSession;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameSessionRepository extends JpaRepository<GameSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from GameSession session where session.id = :id and session.player.id = :playerId")
    Optional<GameSession> findByIdForUpdateAndPlayerId(
            @Param("id") UUID id, @Param("playerId") UUID playerId
    );

    Optional<GameSession> findByIdAndPlayer_Id(UUID id, UUID playerId);

    Optional<GameSession> findByPlayer_IdAndClientRequestId(UUID playerId, UUID clientRequestId);

    List<GameSession> findAllByPlayer_IdOrderByUpdatedAtDesc(UUID playerId);
}
