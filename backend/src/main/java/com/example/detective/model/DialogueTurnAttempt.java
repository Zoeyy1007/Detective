package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dialogue_turn_attempts")
public class DialogueTurnAttempt extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "dialogue_turn_id", nullable = false)
    private DialogueTurn dialogueTurn;

    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Column(name = "expected_context_revision", nullable = false)
    private long expectedContextRevision;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private DialogueTurnStatus status = DialogueTurnStatus.PENDING;

    @Column(name = "processing_started_at", nullable = false)
    private Instant processingStartedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "failed_at")
    private Instant failedAt;

    @Column(name = "failure_code", length = 80)
    private String failureCode;

    @Column(name = "failure_message", columnDefinition = "text")
    private String failureMessage;

    @Column(name = "failure_error_id")
    private UUID failureErrorId;

    @Column(name = "provider_response_id", length = 200)
    private String providerResponseId;

    @Column(name = "provider_ms")
    private Double providerMs;

    @Column(name = "retrieval_ms")
    private Double retrievalMs;

    protected DialogueTurnAttempt() {
    }

    public DialogueTurnAttempt(DialogueTurn turn) {
        this.dialogueTurn = turn;
        this.attemptId = turn.getCurrentAttemptId();
        this.attemptNumber = turn.getAttemptCount();
        this.expectedContextRevision = turn.getExpectedContextRevision();
        this.processingStartedAt = turn.getProcessingStartedAt();
    }

    public void complete(String providerResponseId, double providerMs, double retrievalMs, Instant now) {
        if (status != DialogueTurnStatus.PENDING) return;
        status = DialogueTurnStatus.COMPLETED;
        this.providerResponseId = providerResponseId;
        this.providerMs = Math.max(0, providerMs);
        this.retrievalMs = Math.max(0, retrievalMs);
        completedAt = now;
    }

    public void fail(String code, String message, UUID errorId, Instant now) {
        if (status != DialogueTurnStatus.PENDING) return;
        status = DialogueTurnStatus.FAILED;
        failureCode = code;
        failureMessage = message;
        failureErrorId = errorId;
        failedAt = now;
    }

    public UUID getAttemptId() { return attemptId; }
    public int getAttemptNumber() { return attemptNumber; }
    public long getExpectedContextRevision() { return expectedContextRevision; }
    public DialogueTurnStatus getStatus() { return status; }
    public Instant getProcessingStartedAt() { return processingStartedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getFailedAt() { return failedAt; }
    public String getFailureCode() { return failureCode; }
    public String getFailureMessage() { return failureMessage; }
    public UUID getFailureErrorId() { return failureErrorId; }
    public String getProviderResponseId() { return providerResponseId; }
    public Double getProviderMs() { return providerMs; }
    public Double getRetrievalMs() { return retrievalMs; }
}
