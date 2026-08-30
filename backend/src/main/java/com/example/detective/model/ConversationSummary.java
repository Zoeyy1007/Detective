package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "conversation_summaries")
public class ConversationSummary extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "covered_through_message_id")
    private Message coveredThroughMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "summary_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> summary = new LinkedHashMap<>();

    @Column(name = "estimated_tokens", nullable = false)
    private int estimatedTokens;

    protected ConversationSummary() {
    }

    public ConversationSummary(
            Conversation conversation,
            Message coveredThroughMessage,
            Map<String, Object> summary,
            int estimatedTokens
    ) {
        this.conversation = conversation;
        this.coveredThroughMessage = coveredThroughMessage;
        this.summary = new LinkedHashMap<>(summary);
        this.estimatedTokens = estimatedTokens;
    }

    public Message getCoveredThroughMessage() {
        return coveredThroughMessage;
    }

    public Map<String, Object> getSummary() {
        return Map.copyOf(summary);
    }

    public int getEstimatedTokens() {
        return estimatedTokens;
    }
}
