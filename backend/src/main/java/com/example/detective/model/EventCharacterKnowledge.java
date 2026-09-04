package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reveal_condition_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> revealCondition = new LinkedHashMap<>();

    protected EventCharacterKnowledge() {
    }

    public EventCharacterKnowledge(
            TimelineEvent event, DetectiveCharacter character, boolean concealed, String coverStory
    ) {
        this(event, character, concealed, coverStory, Map.of());
    }

    public EventCharacterKnowledge(
            TimelineEvent event, DetectiveCharacter character, boolean concealed, String coverStory,
            Map<String, Object> revealCondition
    ) {
        this.event = event;
        this.character = character;
        this.concealed = concealed;
        this.coverStory = coverStory;
        this.revealCondition = revealCondition == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(revealCondition);
    }

    public TimelineEvent getEvent() { return event; }
    public DetectiveCharacter getCharacter() { return character; }
    public boolean isConcealed() { return concealed; }
    public String getCoverStory() { return coverStory; }
    public Map<String, Object> getRevealCondition() { return Map.copyOf(revealCondition); }
}
