package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "story_versions")
public class StoryVersion extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_id", nullable = false)
    private Story story;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(name = "intro_markdown", columnDefinition = "text")
    private String introMarkdown;

    @Column(name = "published_title", length = 240)
    private String publishedTitle;

    @Column(name = "published_description", columnDefinition = "text")
    private String publishedDescription;

    @Column(name = "setting_markdown", columnDefinition = "text")
    private String settingMarkdown;

    @Column(name = "social_norms_markdown", columnDefinition = "text")
    private String socialNormsMarkdown;

    @Column(name = "world_rules_markdown", columnDefinition = "text")
    private String worldRulesMarkdown;

    @Column(name = "initial_public_facts_markdown", columnDefinition = "text")
    private String initialPublicFactsMarkdown;

    @Column(name = "research_notes_markdown", columnDefinition = "text")
    private String researchNotesMarkdown;

    @Column(name = "game_instructions_markdown", columnDefinition = "text")
    private String gameInstructionsMarkdown;

    @Column(length = 160)
    private String dateline;

    @Column(name = "location_label", length = 160)
    private String locationLabel;

    @Column(name = "victim_name", length = 200)
    private String victimName;

    @Column(name = "incident_location", length = 240)
    private String incidentLocation;

    @Column(name = "incident_window", length = 160)
    private String incidentWindow;

    @Column(name = "timeline_start_date")
    private LocalDate timelineStartDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "solution_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> solution = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "manifest_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> manifest = new LinkedHashMap<>();

    @Column(name = "published_at")
    private Instant publishedAt;

    protected StoryVersion() {
    }

    public StoryVersion(Story story, int versionNumber) {
        this.story = story;
        this.versionNumber = versionNumber;
        this.status = "DRAFT";
    }

    public void update(
            String introMarkdown,
            String settingMarkdown,
            String socialNormsMarkdown,
            String worldRulesMarkdown,
            String initialPublicFactsMarkdown,
            String researchNotesMarkdown,
            String dateline,
            String locationLabel,
            String victimName,
            String incidentLocation,
            String incidentWindow,
            LocalDate timelineStartDate
    ) {
        this.introMarkdown = introMarkdown;
        this.settingMarkdown = settingMarkdown;
        this.socialNormsMarkdown = socialNormsMarkdown;
        this.worldRulesMarkdown = worldRulesMarkdown;
        this.initialPublicFactsMarkdown = initialPublicFactsMarkdown;
        this.researchNotesMarkdown = researchNotesMarkdown;
        this.dateline = dateline;
        this.locationLabel = locationLabel;
        this.victimName = victimName;
        this.incidentLocation = incidentLocation;
        this.incidentWindow = incidentWindow;
        this.timelineStartDate = timelineStartDate;
    }

    public void publish() {
        this.status = "PUBLISHED";
        this.publishedAt = Instant.now();
    }

    public void publish(String title, String description) {
        this.publishedTitle = title;
        this.publishedDescription = description;
        publish();
    }

    public String getPublishedTitle() { return publishedTitle; }
    public String getPublishedDescription() { return publishedDescription; }

    public Story getStory() {
        return story;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public String getStatus() {
        return status;
    }

    public String getDateline() {
        return dateline;
    }

    public String getLocationLabel() {
        return locationLabel;
    }

    public String getVictimName() {
        return victimName;
    }

    public String getIncidentLocation() {
        return incidentLocation;
    }

    public String getIncidentWindow() {
        return incidentWindow;
    }

    public LocalDate getTimelineStartDate() { return timelineStartDate; }

    public String getIntroMarkdown() { return introMarkdown; }
    public String getSettingMarkdown() { return settingMarkdown; }
    public String getSocialNormsMarkdown() { return socialNormsMarkdown; }
    public String getWorldRulesMarkdown() { return worldRulesMarkdown; }
    public String getInitialPublicFactsMarkdown() { return initialPublicFactsMarkdown; }
    public String getResearchNotesMarkdown() { return researchNotesMarkdown; }
    public String getGameInstructionsMarkdown() { return gameInstructionsMarkdown; }
    public Map<String, Object> getSolution() { return Map.copyOf(solution); }
    public Instant getPublishedAt() { return publishedAt; }

    public void setGameInstructionsMarkdown(String gameInstructionsMarkdown) {
        this.gameInstructionsMarkdown = gameInstructionsMarkdown;
    }
}
