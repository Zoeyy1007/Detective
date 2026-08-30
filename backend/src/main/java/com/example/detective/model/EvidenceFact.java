package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "evidence_facts")
public class EvidenceFact extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evidence_id", nullable = false)
    private Evidence evidence;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fact_id", nullable = false)
    private Fact fact;

    @Column(name = "relationship_type", nullable = false, length = 40)
    private String relationshipType = "SUPPORTS";

    protected EvidenceFact() {
    }

    public EvidenceFact(Evidence evidence, Fact fact, String relationshipType) {
        this.evidence = evidence;
        this.fact = fact;
        this.relationshipType = relationshipType;
    }

    public Evidence getEvidence() { return evidence; }
    public Fact getFact() { return fact; }
    public String getRelationshipType() { return relationshipType; }
}
