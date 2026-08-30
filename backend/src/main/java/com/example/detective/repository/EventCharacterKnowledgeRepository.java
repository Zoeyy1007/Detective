package com.example.detective.repository;

import com.example.detective.model.EventCharacterKnowledge;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventCharacterKnowledgeRepository extends JpaRepository<EventCharacterKnowledge, UUID> {
    List<EventCharacterKnowledge> findAllByEvent_Id(UUID eventId);

    List<EventCharacterKnowledge> findAllByCharacter_Id(UUID characterId);

    void deleteAllByEvent_StoryVersion_Id(UUID storyVersionId);
}
