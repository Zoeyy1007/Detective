package com.example.detective.repository;

import com.example.detective.model.StoryEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryEventRepository extends JpaRepository<StoryEvent, UUID> {
    List<StoryEvent> findAllByStoryVersion_Id(UUID storyVersionId);

    List<StoryEvent> findAllByStoryVersion_IdAndEventKindOrderBySortOrderAsc(UUID storyVersionId, String eventKind);

    List<StoryEvent> findAllByStoryVersion_IdAndEventKindOrderByEventDateAscEventTimeAscSortOrderAsc(
            UUID storyVersionId, String eventKind
    );

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
