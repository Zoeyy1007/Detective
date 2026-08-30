package com.example.detective.repository;

import com.example.detective.model.DetectiveCharacter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CharacterRepository extends JpaRepository<DetectiveCharacter, UUID> {
    List<DetectiveCharacter> findAllByStoryVersion_IdOrderBySortOrderAsc(UUID storyVersionId);

    Optional<DetectiveCharacter> findByStoryVersion_IdAndKey(UUID storyVersionId, String key);

    long countByStoryVersion_Id(UUID storyVersionId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
