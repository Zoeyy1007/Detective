package com.example.detective.repository;

import com.example.detective.model.EvidenceFact;
import java.util.UUID;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvidenceFactRepository extends JpaRepository<EvidenceFact, UUID> {
    List<EvidenceFact> findAllByEvidence_Id(UUID evidenceId);

    void deleteAllByEvidence_StoryVersion_Id(UUID storyVersionId);
}
