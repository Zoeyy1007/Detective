package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "game_state_transitions")
public class GameStateTransition extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_state_id", nullable = false)
    private GameStateDefinition sourceState;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_state_id", nullable = false)
    private GameStateDefinition targetState;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private StoryEvent event;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asked_character_id")
    private DetectiveCharacter askedCharacter;

    @Column(name = "asked_about_keyword")
    private String askedAboutKeyword;

    @Column(name = "child_order", nullable = false)
    private int childOrder;

    protected GameStateTransition() {
    }

    public GameStateTransition(
            StoryVersion storyVersion, GameStateDefinition sourceState, GameStateDefinition targetState,
            StoryEvent event, DetectiveCharacter askedCharacter, String askedAboutKeyword, int childOrder
    ) {
        this.storyVersion = storyVersion;
        this.sourceState = sourceState;
        this.targetState = targetState;
        this.event = event;
        this.askedCharacter = askedCharacter;
        this.askedAboutKeyword = askedAboutKeyword;
        this.childOrder = childOrder;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public GameStateDefinition getSourceState() { return sourceState; }
    public GameStateDefinition getTargetState() { return targetState; }
    public StoryEvent getEvent() { return event; }
    public DetectiveCharacter getAskedCharacter() { return askedCharacter; }
    public String getAskedAboutKeyword() { return askedAboutKeyword; }
    public int getChildOrder() { return childOrder; }
}
