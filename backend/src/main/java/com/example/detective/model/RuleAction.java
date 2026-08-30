package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "rule_actions")
public class RuleAction extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id", nullable = false)
    private RuleDefinition rule;

    @Column(name = "action_order", nullable = false)
    private int actionOrder;

    @Column(name = "action_type", nullable = false, length = 80)
    private String actionType;

    @Column(name = "target_type", length = 80)
    private String targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "configuration_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> configuration = new LinkedHashMap<>();

    protected RuleAction() {
    }

    public RuleAction(
            RuleDefinition rule, int actionOrder, String actionType,
            String targetType, UUID targetId, Map<String, Object> configuration
    ) {
        this.rule = rule;
        this.actionOrder = actionOrder;
        this.actionType = actionType;
        this.targetType = targetType;
        this.targetId = targetId;
        this.configuration = configuration == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(configuration);
    }

    public RuleDefinition getRule() {
        return rule;
    }

    public int getActionOrder() {
        return actionOrder;
    }

    public String getActionType() {
        return actionType;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public Map<String, Object> getConfiguration() {
        return Map.copyOf(configuration);
    }
}
