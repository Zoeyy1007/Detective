package com.example.detective.model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "conversation_presented_evidence")
public class ConversationPresentedEvidence extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evidence_id", nullable = false)
    private Evidence evidence;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "first_presented_message_id", nullable = false)
    private Message firstPresentedMessage;

    protected ConversationPresentedEvidence() {
    }

    public ConversationPresentedEvidence(
            Conversation conversation, Evidence evidence, Message firstPresentedMessage
    ) {
        this.conversation = conversation;
        this.evidence = evidence;
        this.firstPresentedMessage = firstPresentedMessage;
    }

    public Conversation getConversation() { return conversation; }
    public Evidence getEvidence() { return evidence; }
    public Message getFirstPresentedMessage() { return firstPresentedMessage; }
}
