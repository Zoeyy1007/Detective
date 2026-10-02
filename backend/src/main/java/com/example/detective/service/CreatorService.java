package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.StoryRepository;
import com.example.detective.repository.StoryVersionRepository;
import com.example.detective.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreatorService {
    private static final Set<String> SAMPLE_STORY_SLUGS = Set.of("the-silent-return", "the-meridian-echo");

    private final StoryRepository storyRepository;
    private final StoryVersionRepository versionRepository;
    private final UserRepository userRepository;
    private final CreatorDocumentValidator validator;
    private final CreatorContentWriter contentWriter;
    private final CreatorDocumentReader documentReader;

    public CreatorService(
            StoryRepository storyRepository,
            StoryVersionRepository versionRepository,
            UserRepository userRepository,
            CreatorDocumentValidator validator,
            CreatorContentWriter contentWriter,
            CreatorDocumentReader documentReader
    ) {
        this.storyRepository = storyRepository;
        this.versionRepository = versionRepository;
        this.userRepository = userRepository;
        this.validator = validator;
        this.contentWriter = contentWriter;
        this.documentReader = documentReader;
    }

    @Transactional(readOnly = true)
    public List<StoryListItem> listStories(UUID creatorId) {
        return storyRepository.findAllByOrderByUpdatedAtDesc().stream()
                .filter(story -> isSample(story) || isOwnedBy(story, creatorId))
                .map(story -> {
                    StoryVersion version = latestVersion(story);
                    return new StoryListItem(
                            story.getId(), story.getTitle(), isSample(story), isOwnedBy(story, creatorId),
                            version.getId(), version.getVersionNumber(), version.getStatus(), version.getUpdatedAt()
                    );
                }).toList();
    }

    @Transactional
    public StoryDocument createStory(UUID creatorId, CreateStoryRequest request) {
        String title = validator.required(request.title(), "Story title");
        UserAccount creator = userRepository.findById(creatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Creator account not found: " + creatorId));
        UUID internalKey = UUID.randomUUID();
        String slug = "story-" + internalKey;
        String code = "STORY-" + internalKey.toString().substring(0, 12).toUpperCase(Locale.ROOT);
        Story story = storyRepository.save(new Story(slug, 0, code, title, null, creator));
        StoryVersion version = versionRepository.save(new StoryVersion(story, 1));
        contentWriter.initializeVersion(version);
        return toDocument(story, version, creatorId);
    }

    @Transactional(readOnly = true)
    public StoryDocument getStory(UUID creatorId, UUID storyId) {
        Story story = findAccessibleStory(storyId, creatorId);
        return toDocument(story, latestVersion(story), creatorId);
    }

    @Transactional
    public StoryDocument createDraft(UUID creatorId, UUID storyId) {
        Story story = findOwnedStory(storyId, creatorId);
        StoryVersion source = latestVersion(story);
        if ("DRAFT".equals(source.getStatus())) return toDocument(story, source, creatorId);
        StoryVersion draft = new StoryVersion(story, source.getVersionNumber() + 1);
        draft.update(
                source.getIntroMarkdown(), source.getSettingMarkdown(), source.getSocialNormsMarkdown(),
                source.getWorldRulesMarkdown(), source.getInitialPublicFactsMarkdown(), source.getResearchNotesMarkdown(),
                source.getDateline(), source.getLocationLabel(), source.getVictimName(), source.getIncidentLocation(),
                source.getIncidentWindow(), source.getTimelineStartDate()
        );
        draft.setGameInstructionsMarkdown(source.getGameInstructionsMarkdown());
        versionRepository.save(draft);
        cloneContent(source, draft);
        return toDocument(story, draft, creatorId);
    }

    @Transactional
    public StoryDocument saveStory(UUID creatorId, UUID storyId, SaveStoryDocument request) {
        Story story = findOwnedStory(storyId, creatorId);
        StoryVersion draft = versionRepository
                .findFirstByStory_IdAndStatusOrderByVersionNumberDesc(storyId, "DRAFT")
                .orElseThrow(() -> validator.invalid(
                        "This story has no editable draft. Create a draft version first."
                ));
        String title = validator.required(request.title(), "Story title");
        VersionInput version = request.version() == null ? validator.emptyVersion() : request.version();
        List<CharacterInput> characters = validator.safe(request.characters());
        List<FactInput> facts = validator.withGeneratedFactKeys(validator.safe(request.facts()));
        List<EvidenceInput> evidence = validator.safe(request.evidence());
        List<TimelineInput> timeline = validator.safe(request.timeline());
        List<EventInput> events = validator.safe(request.events());
        if (request.relationships() == null) {
            throw validator.invalid("Relationships must be included when saving a story.");
        }
        validator.rejectNullEntries(request.relationships(), "Relationships");
        List<RelationshipInput> relationships = request.relationships();
        List<StateInput> states = validator.ensureRootState(validator.safe(request.states()));
        List<RuleInput> rules = validator.safe(request.rules());
        validator.validateDocument(
                version, characters, facts, evidence, timeline, events, relationships, states, rules, false
        );
        story.updateCreatorMetadata(title, request.description());
        draft.update(
                version.introMarkdown(), version.settingMarkdown(), version.socialNormsMarkdown(),
                version.worldRulesMarkdown(), version.initialPublicFactsMarkdown(), version.researchNotesMarkdown(),
                version.dateline(), version.locationLabel(), version.victimName(), version.incidentLocation(),
                version.incidentWindow(), validator.parseDate(version.timelineStartDate())
        );
        contentWriter.replaceContent(
                draft, characters, facts, evidence, timeline, events, relationships, states, rules
        );
        return toDocument(story, draft, creatorId);
    }

    @Transactional
    public StoryDocument publish(UUID creatorId, UUID storyId) {
        Story story = findOwnedStory(storyId, creatorId);
        StoryVersion draft = versionRepository
                .findFirstByStory_IdAndStatusOrderByVersionNumberDesc(storyId, "DRAFT")
                .orElseThrow(() -> validator.invalid("This story has no draft to publish."));
        StoryDocument document = toDocument(story, draft, creatorId);
        validator.validateDocument(
                documentReader.toInput(document.version()),
                document.characters().stream().map(documentReader::toInput).toList(),
                document.facts().stream().map(documentReader::toInput).toList(),
                document.evidence().stream().map(documentReader::toInput).toList(),
                document.timeline().stream().map(documentReader::toInput).toList(),
                document.events().stream().map(documentReader::toInput).toList(),
                document.relationships().stream().map(documentReader::toInput).toList(),
                document.states().stream().map(documentReader::toInput).toList(),
                document.rules().stream().map(documentReader::toInput).toList(),
                true
        );
        contentWriter.completeRelationshipMap(draft);
        draft.publish();
        return toDocument(story, draft, creatorId);
    }

    private void cloneContent(StoryVersion source, StoryVersion target) {
        Story story = source.getStory();
        UUID creatorId = story.getCreatedBy().getId();
        StoryDocument document = toDocument(story, source, creatorId);
        contentWriter.replaceContent(
                target,
                document.characters().stream().map(documentReader::toInput).toList(),
                document.facts().stream().map(documentReader::toInput).toList(),
                document.evidence().stream().map(documentReader::toInput).toList(),
                document.timeline().stream().map(documentReader::toInput).toList(),
                document.events().stream().map(documentReader::toInput).toList(),
                document.relationships().stream().map(documentReader::toInput).toList(),
                document.states().stream().map(documentReader::toInput).toList(),
                document.rules().stream().map(documentReader::toInput).toList()
        );
    }

    private StoryDocument toDocument(Story story, StoryVersion version, UUID creatorId) {
        return documentReader.toDocument(story, version, isSample(story), isOwnedBy(story, creatorId));
    }

    private Story findStory(UUID storyId) {
        return storyRepository.findById(storyId)
                .orElseThrow(() -> new ResourceNotFoundException("Story not found: " + storyId));
    }

    private Story findAccessibleStory(UUID storyId, UUID creatorId) {
        Story story = findStory(storyId);
        if (!isSample(story) && !isOwnedBy(story, creatorId)) {
            throw new ResourceNotFoundException("Story not found: " + storyId);
        }
        return story;
    }

    private Story findOwnedStory(UUID storyId, UUID creatorId) {
        Story story = findStory(storyId);
        if (!isOwnedBy(story, creatorId)) {
            throw validator.invalid("Only the story's creator can change it.");
        }
        return story;
    }

    private boolean isOwnedBy(Story story, UUID creatorId) {
        return story.getCreatedBy() != null && story.getCreatedBy().getId().equals(creatorId);
    }

    private StoryVersion latestVersion(Story story) {
        return versionRepository.findFirstByStory_IdOrderByVersionNumberDesc(story.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Story has no version: " + story.getId()));
    }

    private boolean isSample(Story story) {
        return SAMPLE_STORY_SLUGS.contains(story.getSlug());
    }
}
