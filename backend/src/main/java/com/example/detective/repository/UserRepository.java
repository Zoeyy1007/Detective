package com.example.detective.repository;

import com.example.detective.model.UserAccount;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.util.List;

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
}
