package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "locations")
public class Location extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "location_key", nullable = false, length = 160)
    private String key;

    @Column(nullable = false, length = 240)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "location_type", length = 80)
    private String type;

    protected Location() {
    }
}
