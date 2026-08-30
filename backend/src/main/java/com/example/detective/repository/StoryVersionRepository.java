package com.example.detective.repository;

import com.example.detective.model.StoryVersion;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryVersionRepository extends JpaRepository<StoryVersion, UUID> {
    Optional<StoryVersion> findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(String slug, String status);

    Optional<StoryVersion> findFirstByStory_IdOrderByVersionNumberDesc(UUID storyId);

    Optional<StoryVersion> findFirstByStory_IdAndStatusOrderByVersionNumberDesc(UUID storyId, String status);

    List<StoryVersion> findAllByStory_IdOrderByVersionNumberDesc(UUID storyId);
}
