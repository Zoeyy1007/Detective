package com.example.detective.repository;

import com.example.detective.model.TimelineEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimelineEventRepository extends JpaRepository<TimelineEvent, UUID> {
    List<TimelineEvent> findAllByStoryVersion_Id(UUID storyVersionId);

    List<TimelineEvent> findAllByStoryVersion_IdAndEventKindOrderBySortOrderAsc(UUID storyVersionId, String eventKind);

    List<TimelineEvent> findAllByStoryVersion_IdAndEventKindOrderByEventDateAscEventTimeAscSortOrderAsc(
            UUID storyVersionId, String eventKind
    );

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
