package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "relationship_event_links")
public class RelationshipEventLink extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "relationship_id", nullable = false)
    private CharacterRelationship relationship;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private TimelineEvent event;

    @Column(columnDefinition = "text")
    private String interpretation;

    protected RelationshipEventLink() {
    }

    public RelationshipEventLink(CharacterRelationship relationship, TimelineEvent event, String interpretation) {
        this.relationship = relationship;
        this.event = event;
        this.interpretation = interpretation;
    }

    public CharacterRelationship getRelationship() { return relationship; }
    public TimelineEvent getEvent() { return event; }
    public String getInterpretation() { return interpretation; }
}
