package com.example.detective.service;

import com.example.detective.repository.AuthSessionRepository;
import com.example.detective.repository.UserRepository;
import com.example.detective.repository.PasswordResetTokenRepository;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthCleanupService {
    private final AuthSessionRepository sessions;
    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;

    public AuthCleanupService(
            AuthSessionRepository sessions,
            UserRepository users,
            PasswordResetTokenRepository resetTokens
    ) {
        this.sessions = sessions;
        this.users = users;
        this.resetTokens = resetTokens;
    }

    @Scheduled(cron = "0 17 3 * * *")
    @Transactional
    public void removeExpiredAuthenticationData() {
        Instant now = Instant.now();
        sessions.deleteExpiredOrRevoked(now);
        resetTokens.deleteExpiredOrUsed(now);
        users.deleteUnusedGuests(now.minus(Duration.ofDays(1)));
    }
}
