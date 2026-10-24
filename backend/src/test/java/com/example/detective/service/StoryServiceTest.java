package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.StoryRepository;
import com.example.detective.repository.StoryVersionRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StoryServiceTest {
    private final StoryRepository stories = mock(StoryRepository.class);
    private final StoryVersionRepository versions = mock(StoryVersionRepository.class);
    private final CharacterRepository characters = mock(CharacterRepository.class);
    private final EvidenceRepository evidence = mock(EvidenceRepository.class);
    private final GameSessionRepository games = mock(GameSessionRepository.class);
    private final StoryService service = new StoryService(stories, versions, characters, evidence, games);

    @Test
    void publishedStoryOmitsCharactersUnavailableForDialogue() {
        String slug = "test-case";
        UUID versionId = UUID.randomUUID();
        Story story = mock(Story.class);
        StoryVersion version = mock(StoryVersion.class);
        DetectiveCharacter available = character("witness", true);
        DetectiveCharacter unavailable = character("historical-victim", false);

        when(stories.findBySlug(slug)).thenReturn(Optional.of(story));
        when(versions.findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(slug, "PUBLISHED"))
                .thenReturn(Optional.of(version));
        when(version.getId()).thenReturn(versionId);
        when(characters.findAllByStoryVersion_IdOrderBySortOrderAsc(versionId))
                .thenReturn(List.of(available, unavailable));
        when(evidence.findAllByStoryVersion_IdOrderBySortOrderAsc(versionId)).thenReturn(List.of());

        assertThat(service.getPublishedStory(slug).characters())
                .extracting(character -> character.key())
                .containsExactly("witness");
    }

    private DetectiveCharacter character(String key, boolean dialogueAvailable) {
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        when(character.getKey()).thenReturn(key);
        when(character.isDialogueAvailable()).thenReturn(dialogueAvailable);
        return character;
    }
}
