package com.example.detective.repository;

import com.example.detective.model.RelationshipEventLink;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RelationshipEventLinkRepository extends JpaRepository<RelationshipEventLink, UUID> {
    List<RelationshipEventLink> findAllByRelationship_Id(UUID relationshipId);

    void deleteAllByRelationship_StoryVersion_Id(UUID storyVersionId);
}
