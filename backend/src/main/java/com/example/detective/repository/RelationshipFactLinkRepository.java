package com.example.detective.repository;

import com.example.detective.model.RelationshipFactLink;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RelationshipFactLinkRepository extends JpaRepository<RelationshipFactLink, UUID> {
    List<RelationshipFactLink> findAllByRelationship_Id(UUID relationshipId);
    void deleteAllByRelationship_StoryVersion_Id(UUID storyVersionId);
}
