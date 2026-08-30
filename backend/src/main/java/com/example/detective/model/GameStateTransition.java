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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private TimelineEvent event;

    @Column(name = "child_order", nullable = false)
    private int childOrder;

    protected GameStateTransition() {
    }

    public GameStateTransition(
            StoryVersion storyVersion, GameStateDefinition sourceState, GameStateDefinition targetState,
            TimelineEvent event, int childOrder
    ) {
        this.storyVersion = storyVersion;
        this.sourceState = sourceState;
        this.targetState = targetState;
        this.event = event;
        this.childOrder = childOrder;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public GameStateDefinition getSourceState() { return sourceState; }
    public GameStateDefinition getTargetState() { return targetState; }
    public TimelineEvent getEvent() { return event; }
    public int getChildOrder() { return childOrder; }
}
