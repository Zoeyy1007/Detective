package com.example.detective.repository;

import com.example.detective.model.UserAccount;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.id = :id")
    Optional<UserAccount> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select user from UserAccount user
            where :query = ''
               or lower(user.email) like lower(concat('%', :query, '%'))
               or lower(user.displayName) like lower(concat('%', :query, '%'))
            order by user.email
            """)
    List<UserAccount> searchForBackstage(@Param("query") String query, Pageable pageable);

    @Modifying
    @Query(value = """
            delete from users candidate
            where candidate.account_type = 'GUEST'
              and candidate.created_at < :cutoff
              and not exists (
                  select 1 from game_sessions game where game.player_user_id = candidate.id
              )
            """, nativeQuery = true)
    int deleteUnusedGuests(@Param("cutoff") Instant cutoff);
}
