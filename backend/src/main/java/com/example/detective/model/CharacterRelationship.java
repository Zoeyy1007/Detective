package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "character_relationships")
public class CharacterRelationship extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "knower_character_id", nullable = false)
    private DetectiveCharacter knower;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "known_character_id", nullable = false)
    private DetectiveCharacter knownCharacter;

    @Column(nullable = false)
    private boolean knows;

    @Column(name = "relationship_label", columnDefinition = "text")
    private String relationshipLabel;

    @Column(name = "view_of_character", columnDefinition = "text")
    private String viewOfCharacter;

    protected CharacterRelationship() {
    }

    public CharacterRelationship(
            StoryVersion storyVersion, DetectiveCharacter knower, DetectiveCharacter knownCharacter,
            boolean knows, String relationshipLabel, String viewOfCharacter
    ) {
        this.storyVersion = storyVersion;
        this.knower = knower;
        this.knownCharacter = knownCharacter;
        this.knows = knows;
        this.relationshipLabel = relationshipLabel;
        this.viewOfCharacter = viewOfCharacter;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public DetectiveCharacter getKnower() { return knower; }
    public DetectiveCharacter getKnownCharacter() { return knownCharacter; }
    public boolean isKnows() { return knows; }
    public String getRelationshipLabel() { return relationshipLabel; }
    public String getViewOfCharacter() { return viewOfCharacter; }
}
