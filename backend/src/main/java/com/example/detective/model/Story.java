package com.example.detective.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "stories")
public class Story extends BaseEntity {
    @Column(nullable = false, unique = true, length = 160)
    private String slug;

    @Column(name = "case_number", nullable = false)
    private int caseNumber;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private UserAccount createdBy;

    protected Story() {
    }

    public Story(String slug, int caseNumber, String code, String title, String description, UserAccount createdBy) {
        update(slug, caseNumber, code, title, description);
        this.createdBy = createdBy;
    }

    public void update(String slug, int caseNumber, String code, String title, String description) {
        this.slug = slug;
        this.caseNumber = caseNumber;
        this.code = code;
        this.title = title;
        this.description = description;
    }

    public void updateCreatorMetadata(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public String getSlug() {
        return slug;
    }

    public int getCaseNumber() {
        return caseNumber;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public UserAccount getCreatedBy() {
        return createdBy;
    }
}
