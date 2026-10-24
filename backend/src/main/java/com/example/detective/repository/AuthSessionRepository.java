package com.example.detective.repository;

import com.example.detective.model.AuthSession;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    @EntityGraph(attributePaths = "user")
    Optional<AuthSession> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update AuthSession session set session.revokedAt = CURRENT_TIMESTAMP "
            + "where session.user.id = :userId and session.revokedAt is null")
    void revokeAllForUser(@Param("userId") UUID userId);

    @Modifying
    @Query("delete from AuthSession session "
            + "where session.expiresAt < :now or session.revokedAt is not null")
    int deleteExpiredOrRevoked(@Param("now") Instant now);
}
