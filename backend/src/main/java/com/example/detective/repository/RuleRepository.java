package com.example.detective.repository;

import com.example.detective.model.RuleDefinition;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleRepository extends JpaRepository<RuleDefinition, UUID> {
    List<RuleDefinition> findAllByStoryVersion_IdAndEnabledTrueOrderByEvaluationOrderAsc(UUID storyVersionId);

    long countByStoryVersion_Id(UUID storyVersionId);

    List<RuleDefinition> findAllByStoryVersion_IdOrderByEvaluationOrderAsc(UUID storyVersionId);

    void deleteAllByStoryVersion_Id(UUID storyVersionId);
}
