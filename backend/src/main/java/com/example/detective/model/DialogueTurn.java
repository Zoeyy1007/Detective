package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "dialogue_turns")
public class DialogueTurn extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_session_id", nullable = false)
    private GameSession gameSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "character_id", nullable = false)
    private DetectiveCharacter character;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_message_id", nullable = false)
    private Message playerMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "character_message_id")
    private Message characterMessage;

    @Column(name = "client_turn_id", nullable = false)
    private UUID clientTurnId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private DialogueTurnStatus status = DialogueTurnStatus.PENDING;

    @Column(name = "expected_context_revision", nullable = false)
    private long expectedContextRevision;

    @Column(name = "presented_evidence_key", length = 180)
    private String presentedEvidenceKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "retrieved_evidence_keys_json", nullable = false, columnDefinition = "jsonb")
    private List<String> retrievedEvidenceKeys = new ArrayList<>();

    @Column(name = "should_compact", nullable = false)
    private boolean shouldCompact;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "failure_message", columnDefinition = "text")
    private String failureMessage;

    @Column(name = "failure_error_id")
    private UUID failureErrorId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "failed_at")
    private Instant failedAt;

    @Column(name = "processing_started_at", nullable = false)
    private Instant processingStartedAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 1;

    @Column(name = "current_attempt_id", nullable = false)
    private UUID currentAttemptId;

    @Column(name = "provider_response_id", length = 200)
    private String providerResponseId;

    protected DialogueTurn() {
    }

    public DialogueTurn(
            GameSession gameSession,
            Conversation conversation,
            DetectiveCharacter character,
            Message playerMessage,
            UUID clientTurnId,
            long expectedContextRevision,
            String presentedEvidenceKey,
            List<String> retrievedEvidenceKeys,
            UUID attemptId,
            Instant processingStartedAt
    ) {
        this.gameSession = gameSession;
        this.conversation = conversation;
        this.character = character;
        this.playerMessage = playerMessage;
        this.clientTurnId = clientTurnId;
        this.expectedContextRevision = expectedContextRevision;
        this.presentedEvidenceKey = presentedEvidenceKey;
        this.retrievedEvidenceKeys = new ArrayList<>(retrievedEvidenceKeys);
        this.currentAttemptId = attemptId;
        this.processingStartedAt = processingStartedAt;
    }

    public GameSession getGameSession() { return gameSession; }
    public Conversation getConversation() { return conversation; }
    public DetectiveCharacter getCharacter() { return character; }
    public Message getPlayerMessage() { return playerMessage; }
    public Message getCharacterMessage() { return characterMessage; }
    public UUID getClientTurnId() { return clientTurnId; }
    public DialogueTurnStatus getStatus() { return status; }
    public long getExpectedContextRevision() { return expectedContextRevision; }
    public String getPresentedEvidenceKey() { return presentedEvidenceKey; }
    public List<String> getRetrievedEvidenceKeys() { return List.copyOf(retrievedEvidenceKeys); }
    public boolean shouldCompact() { return shouldCompact; }
    public Integer getTotalTokens() { return totalTokens; }
    public String getFailureCode() { return failureCode; }
    public String getFailureMessage() { return failureMessage; }
    public UUID getFailureErrorId() { return failureErrorId; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getFailedAt() { return failedAt; }
    public Instant getProcessingStartedAt() { return processingStartedAt; }
    public int getAttemptCount() { return attemptCount; }
    public UUID getCurrentAttemptId() { return currentAttemptId; }
    public String getProviderResponseId() { return providerResponseId; }

    public boolean isPending() {
        return status == DialogueTurnStatus.PENDING;
    }

    public boolean isCompleted() {
        return status == DialogueTurnStatus.COMPLETED;
    }

    public boolean isFailed() {
        return status == DialogueTurnStatus.FAILED;
    }

    public boolean isExpired(Instant now, Duration lease) {
        return isPending() && !processingStartedAt.plus(lease).isAfter(now);
    }

    public boolean matchesAttempt(UUID attemptId) {
        return currentAttemptId.equals(attemptId);
    }

    public void retry(
            long contextRevision,
            List<String> retrievedEvidenceKeys,
            UUID attemptId,
            Instant processingStartedAt
    ) {
        requireStatus(DialogueTurnStatus.FAILED, "retry");
        status = DialogueTurnStatus.PENDING;
        expectedContextRevision = contextRevision;
        this.retrievedEvidenceKeys = new ArrayList<>(retrievedEvidenceKeys);
        currentAttemptId = attemptId;
        this.processingStartedAt = processingStartedAt;
        attemptCount++;
        failureCode = null;
        failureMessage = null;
        failureErrorId = null;
        failedAt = null;
        completedAt = null;
        characterMessage = null;
        totalTokens = null;
        providerResponseId = null;
    }

    public void complete(
            Message response,
            boolean compacted,
            int totalTokens,
            String providerResponseId,
            Instant now
    ) {
        requireStatus(DialogueTurnStatus.PENDING, "complete");
        characterMessage = response;
        shouldCompact = compacted;
        this.totalTokens = totalTokens;
        this.providerResponseId = providerResponseId;
        status = DialogueTurnStatus.COMPLETED;
        completedAt = now;
        failureCode = null;
        failureMessage = null;
        failureErrorId = null;
        failedAt = null;
    }

    public void fail(String code, String message, Instant now) {
        fail(code, message, null, now);
    }

    public void fail(String code, String message, UUID errorId, Instant now) {
        if (status != DialogueTurnStatus.PENDING) return;
        status = DialogueTurnStatus.FAILED;
        failureCode = code;
        failureMessage = message;
        failureErrorId = errorId;
        failedAt = now;
    }

    private void requireStatus(DialogueTurnStatus expected, String operation) {
        if (status != expected) {
            throw new IllegalStateException(
                    "Cannot " + operation + " a dialogue turn in status " + status + "."
            );
        }
    }
}
