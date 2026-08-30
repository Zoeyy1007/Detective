package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "event_character_knowledge")
public class EventCharacterKnowledge extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private TimelineEvent event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "character_id", nullable = false)
    private DetectiveCharacter character;

    @Column(nullable = false)
    private boolean concealed;

    @Column(name = "cover_story", columnDefinition = "text")
    private String coverStory;

    protected EventCharacterKnowledge() {
    }

    public EventCharacterKnowledge(
            TimelineEvent event, DetectiveCharacter character, boolean concealed, String coverStory
    ) {
        this.event = event;
        this.character = character;
        this.concealed = concealed;
        this.coverStory = coverStory;
    }

    public TimelineEvent getEvent() { return event; }
    public DetectiveCharacter getCharacter() { return character; }
    public boolean isConcealed() { return concealed; }
    public String getCoverStory() { return coverStory; }
}
