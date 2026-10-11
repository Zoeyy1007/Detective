package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "evidence")
public class Evidence extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "evidence_key", nullable = false, length = 180)
    private String key;

    @Column(nullable = false, length = 280)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "evidence_type", length = 80)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EvidenceCategory category = EvidenceCategory.RECORD;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "testimony_character_id")
    private DetectiveCharacter testimonyCharacter;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "discovery_configuration_json", columnDefinition = "jsonb")
    private EvidenceDiscoveryConfiguration discoveryConfiguration;

    @Column(name = "content_markdown", columnDefinition = "text")
    private String contentMarkdown;

    @Column(name = "file_url", columnDefinition = "text")
    private String fileUrl;

    @Column(name = "initial_visible", nullable = false)
    private boolean initialVisible;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ManyToMany
    @JoinTable(
            name = "evidence_characters",
            joinColumns = @JoinColumn(name = "evidence_id"),
            inverseJoinColumns = @JoinColumn(name = "character_id")
    )
    private Set<DetectiveCharacter> relatedCharacters = new LinkedHashSet<>();

    protected Evidence() {
    }

    public Evidence(
            StoryVersion storyVersion, String key, String title, String description, String type,
            String contentMarkdown, String fileUrl, boolean initialVisible, int sortOrder
    ) {
        this.storyVersion = storyVersion;
        this.key = key;
        this.title = title;
        this.description = description;
        this.type = type;
        this.contentMarkdown = contentMarkdown;
        this.fileUrl = fileUrl;
        this.initialVisible = initialVisible;
        this.sortOrder = sortOrder;
    }

    public String getKey() {
        return key;
    }

    public StoryVersion getStoryVersion() {
        return storyVersion;
    }

    public String getTitle() {
        return title;
    }

    public String getType() {
        return type;
    }

    public EvidenceCategory getCategory() {
        return category;
    }

    public DetectiveCharacter getTestimonyCharacter() {
        return testimonyCharacter;
    }

    public EvidenceDiscoveryConfiguration getDiscoveryConfiguration() {
        return discoveryConfiguration;
    }

    public void configureDiscovery(
            EvidenceCategory category, DetectiveCharacter character,
            EvidenceDiscoveryConfiguration configuration
    ) {
        this.category = category;
        this.testimonyCharacter = character;
        this.discoveryConfiguration = configuration;
    }

    public String getDescription() {
        return description;
    }

    public String getContentMarkdown() {
        return contentMarkdown;
    }

    public String getFileUrl() {
        return fileUrl;
    }

    public boolean isInitialVisible() {
        return initialVisible;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public Set<DetectiveCharacter> getRelatedCharacters() {
        return relatedCharacters;
    }

    public void setRelatedCharacters(Set<DetectiveCharacter> relatedCharacters) {
        this.relatedCharacters = new LinkedHashSet<>(relatedCharacters);
    }
}
