package com.example.detective.model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "relationship_fact_links")
public class RelationshipFactLink extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "relationship_id", nullable = false)
    private CharacterRelationship relationship;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fact_id", nullable = false)
    private Fact fact;

    protected RelationshipFactLink() {
    }

    public RelationshipFactLink(CharacterRelationship relationship, Fact fact) {
        this.relationship = relationship;
        this.fact = fact;
    }

    public CharacterRelationship getRelationship() { return relationship; }
    public Fact getFact() { return fact; }
}
