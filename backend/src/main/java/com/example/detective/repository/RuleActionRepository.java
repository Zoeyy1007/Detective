package com.example.detective.repository;

import com.example.detective.model.RuleAction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleActionRepository extends JpaRepository<RuleAction, UUID> {
    List<RuleAction> findAllByRule_IdOrderByActionOrderAsc(UUID ruleId);

    void deleteAllByRule_StoryVersion_Id(UUID storyVersionId);
}
