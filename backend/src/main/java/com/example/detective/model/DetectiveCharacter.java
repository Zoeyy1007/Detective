package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "characters")
public class DetectiveCharacter extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "character_key", nullable = false, length = 160)
    private String key;

    @Column(nullable = false, length = 240)
    private String name;

    @Column(length = 16)
    private String initials;

    @Column(name = "character_type", nullable = false, length = 80)
    private String type;

    @Column(name = "relationship_label", length = 160)
    private String relationshipLabel;

    @Column(name = "dialogue_available", nullable = false)
    private boolean dialogueAvailable = true;

    @Column(name = "public_description", columnDefinition = "text")
    private String publicDescription;

    @Column(columnDefinition = "text")
    private String personality;

    @Column(name = "hidden_background", columnDefinition = "text")
    private String hiddenBackground;

    @Column(name = "opening_message", columnDefinition = "text")
    private String openingMessage;

    @Column(name = "prompt_markdown", columnDefinition = "text")
    private String promptMarkdown;

    @Column(name = "timeline_markdown", columnDefinition = "text")
    private String timelineMarkdown;

    @Column(name = "demo_reply", columnDefinition = "text")
    private String demoReply;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prior_statement_evidence_id")
    private Evidence priorStatementEvidence;

    protected DetectiveCharacter() {
    }

    public DetectiveCharacter(
            StoryVersion storyVersion, String key, String name, String initials, String type, String relationshipLabel,
            boolean dialogueAvailable,
            String publicDescription, String personality, String hiddenBackground,
            String openingMessage, String promptMarkdown, String timelineMarkdown,
            String demoReply, int sortOrder
    ) {
        this.storyVersion = storyVersion;
        this.key = key;
        this.name = name;
        this.initials = initials;
        this.type = type;
        this.relationshipLabel = relationshipLabel;
        this.dialogueAvailable = dialogueAvailable;
        this.publicDescription = publicDescription;
        this.personality = personality;
        this.hiddenBackground = hiddenBackground;
        this.openingMessage = openingMessage;
        this.promptMarkdown = promptMarkdown;
        this.timelineMarkdown = timelineMarkdown;
        this.demoReply = demoReply;
        this.sortOrder = sortOrder;
    }

    public String getKey() {
        return key;
    }

    public StoryVersion getStoryVersion() {
        return storyVersion;
    }

    public String getName() {
        return name;
    }

    public String getInitials() {
        return initials;
    }

    public String getType() {
        return type;
    }

    public String getRelationshipLabel() {
        return relationshipLabel;
    }

    public boolean isDialogueAvailable() {
        return dialogueAvailable;
    }

    public String getPublicDescription() {
        return publicDescription;
    }

    public String getOpeningMessage() {
        return openingMessage;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public String getPersonality() { return personality; }
    public String getHiddenBackground() { return hiddenBackground; }
    public String getPromptMarkdown() { return promptMarkdown; }
    public String getTimelineMarkdown() { return timelineMarkdown; }
    public String getDemoReply() { return demoReply; }
    public Evidence getPriorStatementEvidence() { return priorStatementEvidence; }

    public void setPriorStatementEvidence(Evidence priorStatementEvidence) {
        this.priorStatementEvidence = priorStatementEvidence;
    }
}
