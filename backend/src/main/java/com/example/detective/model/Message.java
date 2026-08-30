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
@Table(name = "messages")
public class Message extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Column(name = "message_role", nullable = false, length = 24)
    private String role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "structured_response_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> structuredResponse = new LinkedHashMap<>();

    @Column(length = 160)
    private String model;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    protected Message() {
    }

    public Message(
            Conversation conversation,
            String role,
            String content,
            Map<String, Object> structuredResponse,
            String model,
            Integer promptTokens,
            Integer completionTokens
    ) {
        this.conversation = conversation;
        this.role = role;
        this.content = content;
        this.structuredResponse = structuredResponse == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(structuredResponse);
        this.model = model;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public String getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public Map<String, Object> getStructuredResponse() {
        return Map.copyOf(structuredResponse);
    }

    public String getModel() {
        return model;
    }

    public Integer getPromptTokens() {
        return promptTokens;
    }

    public Integer getCompletionTokens() {
        return completionTokens;
    }
}
