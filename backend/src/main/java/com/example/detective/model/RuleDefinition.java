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
@Table(name = "rules")
public class RuleDefinition extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "story_version_id", nullable = false)
    private StoryVersion storyVersion;

    @Column(name = "rule_key", nullable = false, length = 200)
    private String key;

    @Column(nullable = false, length = 280)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "condition_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> condition = new LinkedHashMap<>();

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "evaluation_order", nullable = false)
    private int evaluationOrder;

    protected RuleDefinition() {
    }

    public RuleDefinition(
            StoryVersion storyVersion, String key, String name,
            Map<String, Object> condition, boolean enabled, int evaluationOrder
    ) {
        this.storyVersion = storyVersion;
        this.key = key;
        this.name = name;
        this.condition = new LinkedHashMap<>(condition);
        this.enabled = enabled;
        this.evaluationOrder = evaluationOrder;
    }

    public String getKey() {
        return key;
    }

    public StoryVersion getStoryVersion() {
        return storyVersion;
    }

    public String getName() {
        return name;
    }

    public Map<String, Object> getCondition() {
        return Map.copyOf(condition);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getEvaluationOrder() {
        return evaluationOrder;
    }
}
