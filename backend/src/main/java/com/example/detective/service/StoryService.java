package com.example.detective.service;

import com.example.detective.dto.CharacterSummaryResponse;
import com.example.detective.dto.EvidenceSummaryResponse;
import com.example.detective.dto.StoryDetailResponse;
import com.example.detective.dto.StorySummaryResponse;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.RuleRepository;
import com.example.detective.repository.StoryRepository;
import com.example.detective.repository.StoryVersionRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StoryService {
    private final StoryRepository storyRepository;
    private final StoryVersionRepository storyVersionRepository;
    private final CharacterRepository characterRepository;
    private final EvidenceRepository evidenceRepository;
    private final RuleRepository ruleRepository;

    public StoryService(
            StoryRepository storyRepository,
            StoryVersionRepository storyVersionRepository,
            CharacterRepository characterRepository,
            EvidenceRepository evidenceRepository,
            RuleRepository ruleRepository
    ) {
        this.storyRepository = storyRepository;
        this.storyVersionRepository = storyVersionRepository;
        this.characterRepository = characterRepository;
        this.evidenceRepository = evidenceRepository;
        this.ruleRepository = ruleRepository;
    }

    public List<StorySummaryResponse> listPublishedStories() {
        return storyRepository.findAllByOrderByCaseNumberAsc().stream()
                .filter(story -> storyVersionRepository
                        .findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(story.getSlug(), "PUBLISHED")
                        .isPresent())
                .map(this::toSummary)
                .toList();
    }

    public StoryDetailResponse getPublishedStory(String slug) {
        Story story = storyRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Story not found: " + slug));
        StoryVersion version = storyVersionRepository
                .findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(slug, "PUBLISHED")
                .orElseThrow(() -> new ResourceNotFoundException("No published version exists for story: " + slug));

        List<CharacterSummaryResponse> characters = characterRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId())
                .stream()
                .filter(DetectiveCharacter::isDialogueAvailable)
                .map(character -> new CharacterSummaryResponse(
                        character.getId(),
                        character.getKey(),
                        character.getName(),
                        character.getInitials(),
                        character.getType(),
                        character.getPublicDescription(),
                        character.getOpeningMessage(),
                        character.getSortOrder()
                ))
                .toList();

        List<EvidenceSummaryResponse> evidence = evidenceRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId())
                .stream()
                .map(item -> new EvidenceSummaryResponse(
                        item.getId(),
                        item.getKey(),
                        item.getTitle(),
                        item.getType(),
                        item.isInitialVisible(),
                        item.getSortOrder(),
                        item.getCategory()
                ))
                .toList();

        return new StoryDetailResponse(
                story.getId(),
                story.getSlug(),
                story.getCaseNumber(),
                story.getCode(),
                story.getTitle(),
                version.getVersionNumber(),
                version.getDateline(),
                version.getLocationLabel(),
                version.getVictimName(),
                version.getIncidentLocation(),
                version.getIncidentWindow(),
                characters,
                evidence,
                ruleRepository.countByStoryVersion_Id(version.getId())
        );
    }

    private StorySummaryResponse toSummary(Story story) {
        return new StorySummaryResponse(
                story.getId(),
                story.getSlug(),
                story.getCaseNumber(),
                story.getCode(),
                story.getTitle()
        );
    }
}
