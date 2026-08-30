package com.example.detective.repository;

import com.example.detective.model.Fact;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FactRepository extends JpaRepository<Fact, UUID> {
    long countByStoryVersion_Id(UUID storyVersionId);

    List<Fact> findAllByStoryVersion_IdOrderBySortOrderAsc(UUID storyVersionId);

    Optional<Fact> findByStoryVersion_IdAndKey(UUID storyVersionId, String key);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
