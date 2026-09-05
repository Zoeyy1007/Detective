package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "game_sessions")
public class GameSession extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_user_id", nullable = false)
    private UserAccount player;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private GameSessionStatus status = GameSessionStatus.ACTIVE;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "state_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> state = new LinkedHashMap<>();

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "context_revision", nullable = false)
    private long contextRevision;

    @Column(name = "client_request_id")
    private UUID clientRequestId;

    @Version
    @Column(name = "session_version", nullable = false)
    private long sessionVersion;

    protected GameSession() {
    }

    public GameSession(StoryVersion storyVersion, UserAccount player, UUID clientRequestId) {
        this.storyVersion = storyVersion;
        this.player = player;
        this.clientRequestId = clientRequestId;
        this.status = GameSessionStatus.ACTIVE;
        this.startedAt = Instant.now();
        this.state.put("archiveUnlocked", false);
    }

    public StoryVersion getStoryVersion() {
        return storyVersion;
    }

    public UserAccount getPlayer() {
        return player;
    }

    public String getStatus() {
        return status.name();
    }

    public Map<String, Object> getState() {
        return Map.copyOf(state);
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public long getContextRevision() {
        return contextRevision;
    }

    public UUID getClientRequestId() {
        return clientRequestId;
    }

    public long getSessionVersion() {
        return sessionVersion;
    }

    public void advanceContextRevision() {
        contextRevision++;
    }

    public boolean isSolved() {
        return status == GameSessionStatus.SOLVED;
    }

    public boolean isActive() {
        return status == GameSessionStatus.ACTIVE;
    }

    public boolean isAbandoned() {
        return status == GameSessionStatus.ABANDONED;
    }

    public boolean isArchiveUnlocked() {
        return Boolean.TRUE.equals(state.get("archiveUnlocked"));
    }

    public void markSolved(Instant completedAt) {
        if (isSolved()) return;
        requireActive("solve");
        this.status = GameSessionStatus.SOLVED;
        this.completedAt = completedAt;
    }

    public void unlockArchive() {
        this.state.put("archiveUnlocked", true);
    }

    public Object getStateValue(String key) {
        return state.get(key);
    }

    public void setStateValue(String key, Object value) {
        if (value == null) {
            state.remove(key);
        } else {
            state.put(key, value);
        }
    }

    public boolean hasExecutedRule(String ruleKey) {
        Object value = state.get("executedRuleKeys");
        return value instanceof List<?> values && values.stream().anyMatch(ruleKey::equals);
    }

    public void markRuleExecuted(String ruleKey) {
        List<String> keys = new ArrayList<>();
        Object value = state.get("executedRuleKeys");
        if (value instanceof List<?> values) {
            values.stream().map(String::valueOf).forEach(keys::add);
        }
        if (!keys.contains(ruleKey)) {
            keys.add(ruleKey);
            state.put("executedRuleKeys", keys);
        }
    }

    public boolean abandon(Instant completedAt) {
        if (!isActive()) return false;
        this.status = GameSessionStatus.ABANDONED;
        this.completedAt = completedAt;
        return true;
    }

    private void requireActive(String operation) {
        if (!isActive()) {
            throw new IllegalStateException(
                    "Cannot " + operation + " a game session in status " + status + "."
            );
        }
    }
}
