package com.example.detective.repository;

import com.example.detective.model.CharacterRelationship;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CharacterRelationshipRepository extends JpaRepository<CharacterRelationship, UUID> {
    List<CharacterRelationship> findAllByStoryVersion_Id(UUID storyVersionId);

    List<CharacterRelationship> findAllByStoryVersion_IdAndKnower_Id(UUID storyVersionId, UUID knowerId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
