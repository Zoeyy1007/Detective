package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "conversations")
public class Conversation extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false)
    private GameSession gameSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "character_id", nullable = false)
    private DetectiveCharacter character;

    @Column(nullable = false, length = 24)
    private String status = "ACTIVE";

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected Conversation() {
    }

    public Conversation(GameSession gameSession, DetectiveCharacter character) {
        this.gameSession = gameSession;
        this.character = character;
        this.startedAt = Instant.now();
    }

    public GameSession getGameSession() {
        return gameSession;
    }

    public DetectiveCharacter getCharacter() {
        return character;
    }

    public String getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }
}
