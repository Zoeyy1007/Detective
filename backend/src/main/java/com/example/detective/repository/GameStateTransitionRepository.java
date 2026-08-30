package com.example.detective.repository;

import com.example.detective.model.GameStateTransition;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameStateTransitionRepository extends JpaRepository<GameStateTransition, UUID> {
    List<GameStateTransition> findAllByStoryVersion_IdOrderByChildOrderAsc(UUID storyVersionId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
