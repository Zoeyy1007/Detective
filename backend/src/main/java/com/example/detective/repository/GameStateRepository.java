package com.example.detective.repository;

import com.example.detective.model.GameStateDefinition;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameStateRepository extends JpaRepository<GameStateDefinition, UUID> {
    List<GameStateDefinition> findAllByStoryVersion_IdOrderByStateNumberAsc(UUID storyVersionId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
