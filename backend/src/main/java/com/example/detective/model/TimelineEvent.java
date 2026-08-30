package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "events")
public class TimelineEvent extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "event_characters",
            joinColumns = @JoinColumn(name = "event_id"),
            inverseJoinColumns = @JoinColumn(name = "character_id")
    )
    private Set<DetectiveCharacter> characters = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id")
    private Location location;

    @Column(name = "event_key", nullable = false, length = 160)
    private String key;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "end_at")
    private Instant endAt;

    @Column(name = "location_label", length = 240)
    private String locationLabel;

    @Column(name = "display_time", length = 80)
    private String displayTime;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "publicly_known", nullable = false)
    private boolean publiclyKnown;

    @Column(name = "event_kind", nullable = false, length = 20)
    private String eventKind;

    @Column(name = "event_date")
    private LocalDate eventDate;

    @Column(name = "event_time")
    private LocalTime eventTime;

    protected TimelineEvent() {
    }

    public TimelineEvent(
            StoryVersion storyVersion, Collection<DetectiveCharacter> characters, Location location,
            String key, String title, String description, String locationLabel,
            Instant occurredAt, Instant endAt, String displayTime, int sortOrder,
            boolean publiclyKnown, String eventKind, LocalDate eventDate, LocalTime eventTime
    ) {
        this.storyVersion = storyVersion;
        this.characters = new LinkedHashSet<>(characters);
        this.location = location;
        this.key = key;
        this.title = title;
        this.description = description;
        this.locationLabel = locationLabel;
        this.occurredAt = occurredAt;
        this.endAt = endAt;
        this.displayTime = displayTime;
        this.sortOrder = sortOrder;
        this.publiclyKnown = publiclyKnown;
        this.eventKind = eventKind;
        this.eventDate = eventDate;
        this.eventTime = eventTime;
    }

    public StoryVersion getStoryVersion() { return storyVersion; }
    public Set<DetectiveCharacter> getCharacters() { return Set.copyOf(characters); }
    public Location getLocation() { return location; }
    public String getKey() { return key; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getEndAt() { return endAt; }
    public String getLocationLabel() { return locationLabel; }
    public String getDisplayTime() { return displayTime; }
    public int getSortOrder() { return sortOrder; }
    public boolean isPubliclyKnown() { return publiclyKnown; }
    public String getEventKind() { return eventKind; }
    public LocalDate getEventDate() { return eventDate; }
    public LocalTime getEventTime() { return eventTime; }
}
