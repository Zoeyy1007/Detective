package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "game_states")
public class GameStateDefinition extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "state_key", nullable = false, length = 160)
    private String key;

    @Column(name = "state_number", nullable = false)
    private int stateNumber;

    @ManyToMany
    @JoinTable(
            name = "game_state_evidence_unlocks",
            joinColumns = @JoinColumn(name = "state_id"),
            inverseJoinColumns = @JoinColumn(name = "evidence_id")
    )
    private Set<Evidence> unlockedEvidence = new LinkedHashSet<>();

    protected GameStateDefinition() {
    }

    public GameStateDefinition(StoryVersion storyVersion, String key, int stateNumber) {
        this.storyVersion = storyVersion;
        this.key = key;
        this.stateNumber = stateNumber;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public String getKey() { return key; }
    public int getStateNumber() { return stateNumber; }
    public Set<Evidence> getUnlockedEvidence() { return Set.copyOf(unlockedEvidence); }

    public void setUnlockedEvidence(Set<Evidence> evidence) {
        this.unlockedEvidence = new LinkedHashSet<>(evidence);
    }
}
