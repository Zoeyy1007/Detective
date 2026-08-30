package com.example.detective.repository;

import com.example.detective.model.Evidence;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvidenceRepository extends JpaRepository<Evidence, UUID> {
    List<Evidence> findAllByStoryVersion_IdOrderBySortOrderAsc(UUID storyVersionId);

    Optional<Evidence> findByStoryVersion_IdAndKey(UUID storyVersionId, String key);

    long countByStoryVersion_Id(UUID storyVersionId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
