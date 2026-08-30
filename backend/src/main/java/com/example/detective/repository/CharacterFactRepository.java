package com.example.detective.repository;

import com.example.detective.model.CharacterFact;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CharacterFactRepository extends JpaRepository<CharacterFact, UUID> {
    List<CharacterFact> findAllByCharacter_Id(UUID characterId);

    void deleteAllByCharacter_StoryVersion_Id(UUID storyVersionId);
}
