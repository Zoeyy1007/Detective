package com.example.detective.service;

import com.example.detective.dto.CharacterSummaryResponse;
import com.example.detective.dto.StoryDetailResponse;
import com.example.detective.dto.StorySummaryResponse;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.StoryRepository;
import com.example.detective.repository.StoryVersionRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StoryService {
    private final StoryRepository storyRepository;
    private final StoryVersionRepository storyVersionRepository;
    private final CharacterRepository characterRepository;
    private final EvidenceRepository evidenceRepository;
    private final GameSessionRepository gameSessionRepository;

    public StoryService(
            StoryRepository storyRepository,
            StoryVersionRepository storyVersionRepository,
            CharacterRepository characterRepository,
            EvidenceRepository evidenceRepository,
            GameSessionRepository gameSessionRepository
    ) {
        this.storyRepository = storyRepository;
        this.storyVersionRepository = storyVersionRepository;
        this.characterRepository = characterRepository;
        this.evidenceRepository = evidenceRepository;
        this.gameSessionRepository = gameSessionRepository;
    }

    public List<StorySummaryResponse> listPublishedStories() {
        return storyRepository.findAllByOrderByCaseNumberAsc().stream()
                .flatMap(story -> storyVersionRepository
                        .findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(story.getSlug(), "PUBLISHED")
                        .stream().map(version -> toSummary(story, version)))
                .toList();
    }

    public StoryDetailResponse getPublishedStory(String slug) {
        Story story = storyRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Story not found: " + slug));
        StoryVersion version = storyVersionRepository
                .findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(slug, "PUBLISHED")
                .orElseThrow(() -> new ResourceNotFoundException("No published version exists for story: " + slug));
        return toDetail(story, version);
    }

    public StoryDetailResponse getGameStory(UUID gameId, UUID playerId) {
        var game = gameSessionRepository.findByIdAndPlayer_Id(gameId, playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Game session not found: " + gameId));
        StoryVersion version = game.getStoryVersion();
        return toDetail(version.getStory(), version);
    }

    private List<CharacterSummaryResponse> playableCharacters(StoryVersion version) {
        return characterRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId()).stream()
                .filter(DetectiveCharacter::isDialogueAvailable)
                .map(character -> new CharacterSummaryResponse(
                        character.getId(), character.getKey(), character.getName(), character.getInitials(),
                        character.getType(), character.getPublicDescription(),
                        character.getOpeningMessage(), character.getSortOrder()
                )).toList();
    }

    private StoryDetailResponse toDetail(Story story, StoryVersion version) {
        List<CharacterSummaryResponse> characters = playableCharacters(version);
        String initialCharacterKey = characters.stream().map(CharacterSummaryResponse::key)
                .findFirst().orElse(null);
        return new StoryDetailResponse(
                story.getId(), story.getSlug(), story.getCaseNumber(), story.getCode(), publishedTitle(story, version),
                publishedDescription(story, version), version.getId(), version.getVersionNumber(), version.getIntroMarkdown(),
                version.getDateline(), version.getLocationLabel(), version.getVictimName(),
                version.getIncidentLocation(), version.getIncidentWindow(), initialCharacterKey, characters,
                Math.toIntExact(evidenceRepository.countByStoryVersion_Id(version.getId()))
        );
    }

    private StorySummaryResponse toSummary(Story story, StoryVersion version) {
        List<Evidence> evidence = evidenceRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId());
        int characterCount = (int) playableCharacters(version).stream()
                .filter(character -> !"case-assistant".equals(character.key())).count();
        return new StorySummaryResponse(
                story.getId(), story.getSlug(), story.getCaseNumber(), story.getCode(), publishedTitle(story, version),
                publishedDescription(story, version), version.getLocationLabel(), version.getVictimName(),
                version.getIncidentLocation(), version.getIncidentWindow(), characterCount,
                evidence.size(), (int) evidence.stream().filter(Evidence::isInitialVisible).count()
        );
    }

    private String publishedTitle(Story story, StoryVersion version) {
        return version.getPublishedTitle() == null ? story.getTitle() : version.getPublishedTitle();
    }

    private String publishedDescription(Story story, StoryVersion version) {
        return version.getPublishedTitle() == null ? story.getDescription() : version.getPublishedDescription();
    }
}
