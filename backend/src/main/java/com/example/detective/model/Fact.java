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
@Table(name = "facts")
public class Fact extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "fact_key", nullable = false, length = 160)
    private String key;

    @Column(nullable = false, columnDefinition = "text")
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "fact_type", length = 80)
    private String type;

    @Column(nullable = false)
    private boolean hidden = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ManyToMany
    @JoinTable(
            name = "fact_characters",
            joinColumns = @JoinColumn(name = "fact_id"),
            inverseJoinColumns = @JoinColumn(name = "character_id")
    )
    private Set<DetectiveCharacter> relatedCharacters = new LinkedHashSet<>();

    protected Fact() {
    }

    public Fact(
            StoryVersion storyVersion, String key, String title, String description,
            String type, boolean hidden, int sortOrder
    ) {
        this.storyVersion = storyVersion;
        this.key = key;
        this.title = title;
        this.description = description;
        this.type = type;
        this.hidden = hidden;
        this.sortOrder = sortOrder;
    }

    public String getKey() {
        return key;
    }

    public String getStatement() {
        return title;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }

    public String getType() {
        return type;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public boolean isHidden() { return hidden; }
    public int getSortOrder() { return sortOrder; }
    public Set<DetectiveCharacter> getRelatedCharacters() { return relatedCharacters; }

    public void setRelatedCharacters(Set<DetectiveCharacter> relatedCharacters) {
        this.relatedCharacters = new LinkedHashSet<>(relatedCharacters);
    }
}
