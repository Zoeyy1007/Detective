package com.example.detective.repository;

import com.example.detective.model.PasswordResetToken;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update PasswordResetToken token set token.usedAt = CURRENT_TIMESTAMP "
            + "where token.user.id = :userId and token.usedAt is null")
    void invalidateAllForUser(@Param("userId") UUID userId);

    @Modifying
    @Query("delete from PasswordResetToken token "
            + "where token.expiresAt < :now or token.usedAt is not null")
    int deleteExpiredOrUsed(@Param("now") Instant now);
}
