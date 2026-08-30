package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "session_facts")
public class SessionFact extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false)
    private GameSession gameSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fact_id", nullable = false)
    private Fact fact;

    @Column(name = "source_type", length = 80)
    private String sourceType;

    @Column(name = "source_key", length = 200)
    private String sourceKey;

    @Column(name = "discovered_at", nullable = false)
    private Instant discoveredAt;

    protected SessionFact() {
    }

    public SessionFact(GameSession gameSession, Fact fact, String sourceType, String sourceKey, Instant discoveredAt) {
        this.gameSession = gameSession;
        this.fact = fact;
        this.sourceType = sourceType;
        this.sourceKey = sourceKey;
        this.discoveredAt = discoveredAt;
    }

    public Fact getFact() {
        return fact;
    }

    public String getSourceType() {
        return sourceType;
    }

    public String getSourceKey() {
        return sourceKey;
    }

    public Instant getDiscoveredAt() {
        return discoveredAt;
    }
}
