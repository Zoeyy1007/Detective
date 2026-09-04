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
@Table(name = "character_facts")
public class CharacterFact extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "character_id", nullable = false)
    private DetectiveCharacter character;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fact_id", nullable = false)
    private Fact fact;

    @Column(name = "knowledge_level", nullable = false, length = 40)
    private String knowledgeLevel = "KNOWN";

    @Column(name = "may_reveal", nullable = false)
    private boolean mayReveal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reveal_condition_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> revealCondition = new LinkedHashMap<>();

    protected CharacterFact() {
    }

    public CharacterFact(DetectiveCharacter character, Fact fact, String knowledgeLevel, boolean mayReveal) {
        this(character, fact, knowledgeLevel, mayReveal, Map.of());
    }

    public CharacterFact(
            DetectiveCharacter character,
            Fact fact,
            String knowledgeLevel,
            boolean mayReveal,
            Map<String, Object> revealCondition
    ) {
        this.character = character;
        this.fact = fact;
        this.knowledgeLevel = knowledgeLevel;
        this.mayReveal = mayReveal;
        this.revealCondition = revealCondition == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(revealCondition);
    }

    public DetectiveCharacter getCharacter() { return character; }
    public Fact getFact() { return fact; }
    public String getKnowledgeLevel() { return knowledgeLevel; }
    public boolean isMayReveal() { return mayReveal; }
    public Map<String, Object> getRevealCondition() { return Map.copyOf(revealCondition); }
}
