package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.exception.InvalidCreatorDocumentException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.ConditionEvaluator;
import com.example.detective.model.CharacterFact;
import com.example.detective.model.CharacterRelationship;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EvidenceFact;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameStateDefinition;
import com.example.detective.model.GameStateTransition;
import com.example.detective.model.RuleAction;
import com.example.detective.model.RelationshipEventLink;
import com.example.detective.model.RelationshipFactLink;
import com.example.detective.model.RuleDefinition;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
import com.example.detective.model.StoryEvent;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.CharacterRelationshipRepository;
import com.example.detective.repository.EvidenceFactRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.GameStateRepository;
import com.example.detective.repository.GameStateTransitionRepository;
import com.example.detective.repository.RuleActionRepository;
import com.example.detective.repository.RelationshipEventLinkRepository;
import com.example.detective.repository.RelationshipFactLinkRepository;
import com.example.detective.repository.RuleRepository;
import com.example.detective.repository.StoryRepository;
import com.example.detective.repository.StoryVersionRepository;
import com.example.detective.repository.StoryEventRepository;
import com.example.detective.repository.UserRepository;
import java.time.Instant;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreatorService {
    private static final Set<String> SAMPLE_STORY_SLUGS = Set.of("the-silent-return", "the-meridian-echo");
    private static final Set<String> ACTION_TYPES = Set.of(
            "UNLOCK_EVIDENCE", "DISCOVER_FACT", "TRIGGER_EVENT", "SET_STATE", "MARK_SOLVED", "UNLOCK_ARCHIVE"
    );
    private static final Set<String> CHARACTER_TYPES = Set.of(
            "WITNESS", "SUSPECT", "VICTIM", "OTHER"
    );
    private static final Set<String> REVEAL_CONDITION_TYPES = Set.of(
            "ALWAYS", "EVIDENCE_PRESENTED", "EVIDENCE_DISCOVERED", "FACT_DISCOVERED",
            "MESSAGE_CONTAINS_ANY"
    );

    private final StoryRepository storyRepository;
    private final StoryVersionRepository versionRepository;
    private final CharacterRepository characterRepository;
    private final FactRepository factRepository;
    private final EvidenceRepository evidenceRepository;
    private final StoryEventRepository timelineRepository;
    private final EventCharacterKnowledgeRepository eventKnowledgeRepository;
    private final GameStateRepository gameStateRepository;
    private final GameStateTransitionRepository gameStateTransitionRepository;
    private final CharacterFactRepository characterFactRepository;
    private final CharacterRelationshipRepository relationshipRepository;
    private final RelationshipEventLinkRepository relationshipEventRepository;
    private final RelationshipFactLinkRepository relationshipFactRepository;
    private final EvidenceFactRepository evidenceFactRepository;
    private final RuleRepository ruleRepository;
    private final RuleActionRepository ruleActionRepository;
    private final ConditionEvaluator conditionEvaluator;
    private final UserRepository userRepository;

    public CreatorService(
            StoryRepository storyRepository,
            StoryVersionRepository versionRepository,
            CharacterRepository characterRepository,
            FactRepository factRepository,
            EvidenceRepository evidenceRepository,
            StoryEventRepository timelineRepository,
            EventCharacterKnowledgeRepository eventKnowledgeRepository,
            GameStateRepository gameStateRepository,
            GameStateTransitionRepository gameStateTransitionRepository,
            CharacterFactRepository characterFactRepository,
            CharacterRelationshipRepository relationshipRepository,
            RelationshipEventLinkRepository relationshipEventRepository,
            RelationshipFactLinkRepository relationshipFactRepository,
            EvidenceFactRepository evidenceFactRepository,
            RuleRepository ruleRepository,
            RuleActionRepository ruleActionRepository,
            ConditionEvaluator conditionEvaluator,
            UserRepository userRepository
    ) {
        this.storyRepository = storyRepository;
        this.versionRepository = versionRepository;
        this.characterRepository = characterRepository;
        this.factRepository = factRepository;
        this.evidenceRepository = evidenceRepository;
        this.timelineRepository = timelineRepository;
        this.eventKnowledgeRepository = eventKnowledgeRepository;
        this.gameStateRepository = gameStateRepository;
        this.gameStateTransitionRepository = gameStateTransitionRepository;
        this.characterFactRepository = characterFactRepository;
        this.relationshipRepository = relationshipRepository;
        this.relationshipEventRepository = relationshipEventRepository;
        this.relationshipFactRepository = relationshipFactRepository;
        this.evidenceFactRepository = evidenceFactRepository;
        this.ruleRepository = ruleRepository;
        this.ruleActionRepository = ruleActionRepository;
        this.conditionEvaluator = conditionEvaluator;
        this.userRepository = userRepository;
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
        String title = required(request.title(), "Story title");
        UserAccount creator = userRepository.findById(creatorId)
                .orElseThrow(() -> new ResourceNotFoundException("Creator account not found: " + creatorId));
        UUID internalKey = UUID.randomUUID();
        String slug = "story-" + internalKey;
        String code = "STORY-" + internalKey.toString().substring(0, 12).toUpperCase(Locale.ROOT);
        Story story = storyRepository.save(new Story(slug, 0, code, title, null, creator));
        StoryVersion version = versionRepository.save(new StoryVersion(story, 1));
        gameStateRepository.save(new GameStateDefinition(version, "state-1", 1));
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
                source.getWorldRulesMarkdown(), source.getInitialPublicFactsMarkdown(),
                source.getResearchNotesMarkdown(),
                source.getDateline(), source.getLocationLabel(),
                source.getVictimName(), source.getIncidentLocation(), source.getIncidentWindow(),
                source.getTimelineStartDate()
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
                .orElseThrow(() -> invalid("This story has no editable draft. Create a draft version first."));
        String title = required(request.title(), "Story title");
        VersionInput version = request.version() == null ? emptyVersion() : request.version();
        List<CharacterInput> characters = safe(request.characters());
        List<FactInput> facts = withGeneratedFactKeys(safe(request.facts()));
        List<EvidenceInput> evidence = safe(request.evidence());
        List<TimelineInput> timeline = safe(request.timeline());
        List<EventInput> events = safe(request.events());
        if (request.relationships() == null) {
            throw invalid("Relationships must be included when saving a story.");
        }
        rejectNullEntries(request.relationships(), "Relationships");
        List<RelationshipInput> relationships = request.relationships();
        List<StateInput> states = ensureRootState(safe(request.states()));
        List<RuleInput> rules = safe(request.rules());
        validateDocument(version, characters, facts, evidence, timeline, events, relationships, states, rules, false);
        story.updateCreatorMetadata(title, request.description());
        draft.update(
                version.introMarkdown(), version.settingMarkdown(), version.socialNormsMarkdown(),
                version.worldRulesMarkdown(), version.initialPublicFactsMarkdown(), version.researchNotesMarkdown(),
                version.dateline(), version.locationLabel(),
                version.victimName(), version.incidentLocation(), version.incidentWindow(),
                parseDate(version.timelineStartDate())
        );
        replaceContent(draft, characters, facts, evidence, timeline, events, relationships, states, rules);
        return toDocument(story, draft, creatorId);
    }

    @Transactional
    public StoryDocument publish(UUID creatorId, UUID storyId) {
        Story story = findOwnedStory(storyId, creatorId);
        StoryVersion draft = versionRepository
                .findFirstByStory_IdAndStatusOrderByVersionNumberDesc(storyId, "DRAFT")
                .orElseThrow(() -> invalid("This story has no draft to publish."));
        StoryDocument document = toDocument(story, draft, creatorId);
        validateDocument(
                toInput(document.version()),
                document.characters().stream().map(this::toInput).toList(),
                document.facts().stream().map(this::toInput).toList(),
                document.evidence().stream().map(this::toInput).toList(),
                document.timeline().stream().map(this::toInput).toList(),
                document.events().stream().map(this::toInput).toList(),
                document.relationships().stream().map(this::toInput).toList(),
                document.states().stream().map(this::toInput).toList(),
                document.rules().stream().map(this::toInput).toList(),
                true
        );
        completeRelationshipMap(draft);
        draft.publish();
        return toDocument(story, draft, creatorId);
    }

    private void completeRelationshipMap(StoryVersion version) {
        List<DetectiveCharacter> characters = characterRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId());
        Set<String> storedPairs = relationshipRepository.findAllByStoryVersion_Id(version.getId()).stream()
                .map(item -> relationshipPair(item.getKnower().getId(), item.getKnownCharacter().getId()))
                .collect(Collectors.toSet());
        for (DetectiveCharacter knower : characters) {
            for (DetectiveCharacter known : characters) {
                if (knower.getId().equals(known.getId())) continue;
                if (storedPairs.add(relationshipPair(knower.getId(), known.getId()))) {
                    relationshipRepository.save(new CharacterRelationship(
                            version, knower, known, false, null, null
                    ));
                }
            }
        }
    }

    private String relationshipPair(UUID knowerId, UUID knownId) {
        return knowerId + "\u0000" + knownId;
    }

    private void validateDocument(
            VersionInput version,
            List<CharacterInput> characters,
            List<FactInput> facts,
            List<EvidenceInput> evidence,
            List<TimelineInput> timeline,
            List<EventInput> events,
            List<RelationshipInput> relationships,
            List<StateInput> states,
            List<RuleInput> rules,
            boolean publishing
    ) {
        Set<String> characterKeys = uniqueKeys(characters.stream().map(CharacterInput::key).toList(), "character");
        Set<String> factKeys = uniqueKeys(facts.stream().map(FactInput::key).toList(), "fact");
        Set<String> evidenceKeys = uniqueKeys(evidence.stream().map(EvidenceInput::key).toList(), "evidence");
        List<String> combinedEventKeys = new ArrayList<>(timeline.stream().map(TimelineInput::key).toList());
        combinedEventKeys.addAll(events.stream().map(EventInput::key).toList());
        Set<String> eventKeys = uniqueKeys(combinedEventKeys, "event");
        Set<String> stateKeys = uniqueKeys(states.stream().map(StateInput::key).toList(), "game state");
        uniqueKeys(rules.stream().map(RuleInput::key).toList(), "rule");
        long victimCount = characters.stream()
                .filter(item -> "VICTIM".equals(normalizedCharacterType(item.type())))
                .count();
        if (victimCount > 1) throw invalid("Each story can have at most one victim character.");
        characters.forEach(item -> {
            required(item.name(), "Character name");
            String type = normalizedCharacterType(item.type());
            if (!CHARACTER_TYPES.contains(type)) {
                throw invalid("Character " + item.key() + " has unsupported type " + type + ".");
            }
            if ("OTHER".equals(type)) {
                required(item.relationshipLabel(), "Specific relationship for " + item.name());
            }
            if (item.dialogueAvailable() == null) {
                throw invalid("Choose dialogue availability for " + item.name() + ".");
            }
            requireReferences(item.knownFactKeys(), factKeys, "character " + item.key() + " known fact");
            requireReferences(item.revealableFactKeys(), factKeys, "character " + item.key() + " revealable fact");
            Map<String, Map<String, Object>> revealConditions = factRevealConditions(item.factRevealConditions());
            requireReferences(new ArrayList<>(revealConditions.keySet()), factKeys,
                    "character " + item.key() + " fact reveal condition");
            Set<String> revealable = new HashSet<>(safe(item.revealableFactKeys()));
            revealConditions.forEach((factKey, condition) -> {
                if (!revealable.contains(factKey)) {
                    throw invalid("Character " + item.key() + " has a reveal condition for non-revealable fact "
                            + factKey + ".");
                }
                validateRevealCondition(
                        condition, "fact " + factKey + " for character " + item.key(), evidenceKeys, factKeys
                );
            });
            String priorStatementKey = text(item.priorStatementEvidenceKey());
            if (!priorStatementKey.isBlank() && !evidenceKeys.contains(priorStatementKey)) {
                throw invalid("Character " + item.key() + " references unknown prior-statement evidence " + priorStatementKey);
            }
        });
        facts.forEach(item -> {
            required(item.title(), "Fact title");
            requireReferences(item.relatedCharacterKeys(), characterKeys, "fact " + item.key() + " related character");
        });
        evidence.forEach(item -> {
            required(item.title(), "Evidence title");
            requireReferences(item.relatedFactKeys(), factKeys, "evidence " + item.key() + " related fact");
            requireReferences(item.relatedCharacterKeys(), characterKeys, "evidence " + item.key() + " related character");
        });
        LocalDate timelineStartDate = parseDate(version.timelineStartDate());
        if (!timeline.isEmpty() && timelineStartDate == null) {
            throw invalid("Choose a timeline start day before adding timeline events.");
        }
        timeline.forEach(item -> {
            required(item.title(), "Timeline title");
            if (safe(item.characterKeys()).isEmpty()) {
                throw invalid("Timeline event " + item.key() + " must include at least one person.");
            }
            requireReferences(item.characterKeys(), characterKeys, "timeline event " + item.key() + " person");
            Instant start = parseInstant(item.occurredAt());
            Instant end = parseInstant(item.endAt());
            if (start == null || end == null) {
                throw invalid("Timeline event " + item.key() + " requires a start and end time.");
            }
            if (Duration.between(start, end).toSeconds() < 60) {
                throw invalid("Timeline event " + item.key() + " must last at least one minute.");
            }
            validateEventKnowledge(
                    "timeline event " + item.key(), item.knowledge(), characterKeys, evidenceKeys, factKeys
            );
        });
        events.forEach(item -> {
            required(item.title(), "Event title");
            parseEventDate(item.date());
            parseEventTime(item.time());
            if (safe(item.characterKeys()).isEmpty()) {
                throw invalid("Event " + item.key() + " must include at least one related character.");
            }
            requireReferences(item.characterKeys(), characterKeys, "event " + item.key() + " related character");
            validateEventKnowledge(
                    "event " + item.key(), item.knowledge(), characterKeys, evidenceKeys, factKeys
            );
        });
        Map<String, Set<String>> knownEventsByCharacter = new HashMap<>();
        timeline.forEach(item -> recordKnownEvent(item.key(), item.publiclyKnown(), item.knowledge(),
                characterKeys, knownEventsByCharacter));
        events.forEach(item -> recordKnownEvent(item.key(), item.publiclyKnown(), item.knowledge(),
                characterKeys, knownEventsByCharacter));
        Map<String, Set<String>> knownFactsByCharacter = new HashMap<>();
        Set<String> publicFactKeys = facts.stream().filter(FactInput::publiclyKnown)
                .map(FactInput::key).collect(Collectors.toSet());
        characters.forEach(item -> {
            Set<String> knownFacts = knownFactsByCharacter.computeIfAbsent(item.key(), ignored -> new HashSet<>());
            knownFacts.addAll(publicFactKeys);
            knownFacts.addAll(safe(item.knownFactKeys()));
            knownFacts.addAll(safe(item.revealableFactKeys()));
        });
        Set<String> relationshipPairs = new HashSet<>();
        relationships.forEach(item -> {
            String knower = required(item.knowerCharacterKey(), "Relationship knower");
            String known = required(item.knownCharacterKey(), "Relationship known character");
            requireReferences(List.of(knower, known), characterKeys, "relationship character");
            if (knower.equals(known)) throw invalid("A character cannot have a relationship with themselves.");
            if (!relationshipPairs.add(knower + "\u0000" + known)) {
                throw invalid("Duplicate relationship from " + knower + " to " + known + ".");
            }
            Set<String> linkedFacts = new HashSet<>();
            for (String factKey : safe(item.relatedFactKeys())) {
                String requiredFactKey = required(factKey, "Relationship fact");
                if (!factKeys.contains(requiredFactKey)) throw invalid("Unknown relationship fact: " + requiredFactKey);
                if (!linkedFacts.add(requiredFactKey)) throw invalid("Duplicate relationship fact: " + requiredFactKey);
                if (!knownFactsByCharacter.getOrDefault(knower, Set.of()).contains(requiredFactKey)) {
                    throw invalid("Character " + knower + " does not know relationship fact " + requiredFactKey + ".");
                }
            }
            rejectNullEntries(item.relatedEvents(), "Relationship events");
            Set<String> linkedEvents = new HashSet<>();
            for (RelationshipEventInput link : safe(item.relatedEvents())) {
                String eventKey = required(link.eventKey(), "Relationship event");
                if (!eventKeys.contains(eventKey)) throw invalid("Unknown relationship event: " + eventKey);
                if (!linkedEvents.add(eventKey)) throw invalid("Duplicate relationship event: " + eventKey);
                if (!knownEventsByCharacter.getOrDefault(knower, Set.of()).contains(eventKey)) {
                    throw invalid("Character " + knower + " does not know relationship event " + eventKey + ".");
                }
            }
        });
        Set<Integer> stateNumbers = new HashSet<>();
        List<StateInput> roots = states.stream().filter(item -> text(item.parentKey()).isBlank()).toList();
        if (roots.size() != 1) throw invalid("The game-state tree must contain exactly one beginning state.");
        StateInput root = roots.getFirst();
        if (root.stateNumber() != 1) throw invalid("The beginning state must be state 1.");
        if (!text(root.eventKey()).isBlank()) {
            throw invalid("The beginning state cannot have an unlock condition.");
        }
        Map<String, List<String>> childrenByParent = new LinkedHashMap<>();
        Set<String> parentEventPairs = new HashSet<>();
        states.forEach(item -> {
            if (item.stateNumber() < 1 || !stateNumbers.add(item.stateNumber())) {
                throw invalid("Game-state numbers must be unique positive numbers.");
            }
            requireReferences(item.willUnlockEvidenceKeys(), evidenceKeys, "state " + item.stateNumber() + " evidence");
            String parentKey = text(item.parentKey());
            if (parentKey.isBlank()) return;
            if (!stateKeys.contains(parentKey)) {
                throw invalid("State " + item.stateNumber() + " references unknown parent " + parentKey);
            }
            if (parentKey.equals(item.key())) throw invalid("A game state cannot be its own parent.");
            String eventKey = required(item.eventKey(), "State " + item.stateNumber() + " unlock event");
            if (!eventKeys.contains(eventKey)) {
                throw invalid("State " + item.stateNumber() + " references unknown event " + eventKey);
            }
            if (!parentEventPairs.add(parentKey + "\u0000" + eventKey)) {
                throw invalid("A parent state cannot use the same timeline event for two child states.");
            }
            if (item.childOrder() < 0) throw invalid("Game-state child order cannot be negative.");
            childrenByParent.computeIfAbsent(parentKey, ignored -> new ArrayList<>()).add(item.key());
        });
        childrenByParent.forEach((parent, children) -> {
            if (children.size() > 10) throw invalid("Game state " + parent + " cannot have more than 10 children.");
        });
        Set<String> visitedStates = new HashSet<>();
        visitStateTree(root.key(), childrenByParent, visitedStates);
        if (visitedStates.size() != states.size()) {
            throw invalid("Every game state must be reachable from the beginning state without a cycle.");
        }
        rules.forEach(rule -> {
            required(rule.name(), "Rule name");
            if (rule.condition() == null || !conditionEvaluator.isSupported(rule.condition())) {
                throw invalid("Rule " + rule.key() + " has an unsupported condition tree.");
            }
            validateConditionReferences(rule.key(), rule.condition(), characterKeys, factKeys, evidenceKeys);
            for (ActionInput action : safe(rule.actions())) {
                String type = text(action.actionType()).toUpperCase(Locale.ROOT);
                if (!ACTION_TYPES.contains(type)) throw invalid("Rule " + rule.key() + " has unsupported action " + type);
                if ("UNLOCK_EVIDENCE".equals(type) && !evidenceKeys.contains(action.targetKey())) {
                    throw invalid("Rule " + rule.key() + " targets unknown evidence " + action.targetKey());
                }
                if ("DISCOVER_FACT".equals(type) && !factKeys.contains(action.targetKey())) {
                    throw invalid("Rule " + rule.key() + " targets unknown fact " + action.targetKey());
                }
            }
        });
        if (publishing) {
            if (characters.isEmpty()) throw invalid("A story needs at least one character before publishing.");
        }
    }

    private void validateConditionReferences(
            String ruleKey,
            Map<String, Object> condition,
            Set<String> characterKeys,
            Set<String> factKeys,
            Set<String> evidenceKeys
    ) {
        String type = String.valueOf(condition.getOrDefault("type", "")).toUpperCase(Locale.ROOT);
        if ("CHARACTER_OPENED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("characterKey", ""));
            if (!key.isBlank() && !characterKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown character " + key);
            }
        }
        if ("FACT_DISCOVERED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("factKey", condition.getOrDefault("key", "")));
            if (!key.isBlank() && !factKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown fact " + key);
            }
        }
        if ("EVIDENCE_DISCOVERED".equals(type)) {
            String key = String.valueOf(condition.getOrDefault("evidenceKey", condition.getOrDefault("key", "")));
            if (!key.isBlank() && !evidenceKeys.contains(key)) {
                throw invalid("Rule " + ruleKey + " references unknown evidence " + key);
            }
        }
        Object children = condition.get("conditions");
        if (children instanceof List<?> values) {
            values.stream().filter(Map.class::isInstance).forEach(value -> validateConditionReferences(
                    ruleKey, stringMap((Map<?, ?>) value), characterKeys, factKeys, evidenceKeys
            ));
        }
        Object child = condition.get("condition");
        if (child instanceof Map<?, ?> value) {
            validateConditionReferences(ruleKey, stringMap(value), characterKeys, factKeys, evidenceKeys);
        }
    }

    private Map<String, Object> stringMap(Map<?, ?> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private void replaceContent(
            StoryVersion version,
            List<CharacterInput> characters,
            List<FactInput> facts,
            List<EvidenceInput> evidence,
            List<TimelineInput> timeline,
            List<EventInput> events,
            List<RelationshipInput> relationships,
            List<StateInput> states,
            List<RuleInput> rules
    ) {
        UUID versionId = version.getId();
        ruleActionRepository.deleteAllByRule_StoryVersion_Id(versionId);
        ruleRepository.deleteAllByStoryVersion_Id(versionId);
        gameStateTransitionRepository.deleteAllByStoryVersion_Id(versionId);
        gameStateRepository.deleteAllByStoryVersion_Id(versionId);
        characterFactRepository.deleteAllByCharacter_StoryVersion_Id(versionId);
        relationshipFactRepository.deleteAllByRelationship_StoryVersion_Id(versionId);
        relationshipEventRepository.deleteAllByRelationship_StoryVersion_Id(versionId);
        relationshipRepository.deleteAllByStoryVersion_Id(versionId);
        evidenceFactRepository.deleteAllByEvidence_StoryVersion_Id(versionId);
        eventKnowledgeRepository.deleteAllByEvent_StoryVersion_Id(versionId);
        timelineRepository.deleteAllByStoryVersion_Id(versionId);
        characterRepository.deleteAllByStoryVersion_Id(versionId);
        evidenceRepository.deleteAllByStoryVersion_Id(versionId);
        factRepository.deleteAllByStoryVersion_Id(versionId);
        ruleActionRepository.flush();
        ruleRepository.flush();
        gameStateTransitionRepository.flush();
        gameStateRepository.flush();
        eventKnowledgeRepository.flush();
        relationshipFactRepository.flush();
        relationshipEventRepository.flush();
        relationshipRepository.flush();
        characterRepository.flush();
        evidenceRepository.flush();
        factRepository.flush();

        Map<String, Fact> factsByKey = new LinkedHashMap<>();
        for (int index = 0; index < facts.size(); index++) {
            FactInput item = facts.get(index);
            Fact fact = factRepository.save(new Fact(
                    version, required(item.key(), "Fact key"), item.title(), blankToNull(item.description()),
                    item.publiclyKnown() ? "PUBLIC_KNOWLEDGE" : "PRIVATE_KNOWLEDGE",
                    !item.publiclyKnown(), index
            ));
            factsByKey.put(fact.getKey(), fact);
        }
        Map<String, Evidence> evidenceByKey = evidence.stream().map(item -> evidenceRepository.save(new Evidence(
                version, required(item.key(), "Evidence key"), item.title(), item.description(), blankToNull(item.type()),
                item.contentMarkdown(), item.fileUrl(), item.initialVisible(), item.sortOrder()
        ))).collect(Collectors.toMap(Evidence::getKey, Function.identity()));
        for (EvidenceInput input : evidence) {
            for (String factKey : safe(input.relatedFactKeys())) {
                evidenceFactRepository.save(new EvidenceFact(evidenceByKey.get(input.key()), factsByKey.get(factKey), "SUPPORTS"));
            }
        }
        Map<String, DetectiveCharacter> charactersByKey = characters.stream()
                .map(item -> characterRepository.save(new DetectiveCharacter(
                        version, required(item.key(), "Character key"), item.name(), item.initials(),
                        normalizedCharacterType(item.type()),
                        "OTHER".equals(normalizedCharacterType(item.type())) ? blankToNull(item.relationshipLabel()) : null,
                        item.dialogueAvailable(),
                        item.publicDescription(), item.personality(),
                        item.hiddenBackground(), item.openingMessage(), item.promptMarkdown(), item.timelineMarkdown(),
                        item.demoReply(), item.sortOrder()
                ))).collect(Collectors.toMap(DetectiveCharacter::getKey, Function.identity()));
        for (FactInput input : facts) {
            Set<DetectiveCharacter> relatedCharacters = safe(input.relatedCharacterKeys()).stream()
                    .map(charactersByKey::get)
                    .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            Fact fact = factsByKey.get(input.key());
            fact.setRelatedCharacters(relatedCharacters);
            factRepository.save(fact);
        }
        for (EvidenceInput input : evidence) {
            Set<DetectiveCharacter> relatedCharacters = safe(input.relatedCharacterKeys()).stream()
                    .map(charactersByKey::get)
                    .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            Evidence relatedEvidence = evidenceByKey.get(input.key());
            relatedEvidence.setRelatedCharacters(relatedCharacters);
            evidenceRepository.save(relatedEvidence);
        }
        for (CharacterInput input : characters) {
            String priorStatementKey = text(input.priorStatementEvidenceKey());
            if (!priorStatementKey.isBlank()) {
                DetectiveCharacter character = charactersByKey.get(input.key());
                character.setPriorStatementEvidence(evidenceByKey.get(priorStatementKey));
                characterRepository.save(character);
            }
            Set<String> revealable = new HashSet<>(safe(input.revealableFactKeys()));
            Set<String> known = new HashSet<>(safe(input.knownFactKeys()));
            Map<String, Map<String, Object>> revealConditions = factRevealConditions(input.factRevealConditions());
            known.addAll(revealable);
            for (String factKey : known) {
                characterFactRepository.save(new CharacterFact(
                        charactersByKey.get(input.key()), factsByKey.get(factKey), "KNOWN",
                        revealable.contains(factKey),
                        normalizeRevealCondition(revealConditions.getOrDefault(factKey, Map.of()))
                ));
            }
        }
        Map<String, StoryEvent> eventsByKey = new LinkedHashMap<>();
        for (TimelineInput input : timeline) {
            StoryEvent savedEvent = timelineRepository.save(new StoryEvent(
                    version, safe(input.characterKeys()).stream().map(charactersByKey::get).toList(), null,
                    required(input.key(), "Timeline event key"),
                    input.title(), input.description(), blankToNull(input.locationLabel()),
                    parseInstant(input.occurredAt()), parseInstant(input.endAt()), input.displayTime(), input.sortOrder(),
                    input.publiclyKnown(), "TIMELINE", null, null
            ));
            saveEventKnowledge(savedEvent, input.knowledge(), charactersByKey);
            eventsByKey.put(savedEvent.getKey(), savedEvent);
        }
        for (EventInput input : events) {
            StoryEvent savedEvent = timelineRepository.save(new StoryEvent(
                    version, safe(input.characterKeys()).stream().map(charactersByKey::get).toList(), null,
                    required(input.key(), "Event key"), input.title(), blankToNull(input.description()), null,
                    null, null, null, input.sortOrder(), input.publiclyKnown(),
                    "HISTORICAL", parseEventDate(input.date()), parseEventTime(input.time())
            ));
            saveEventKnowledge(savedEvent, input.knowledge(), charactersByKey);
            eventsByKey.put(savedEvent.getKey(), savedEvent);
        }
        for (RelationshipInput input : relationships) {
            CharacterRelationship relationship = relationshipRepository.save(new CharacterRelationship(
                    version, charactersByKey.get(input.knowerCharacterKey()),
                    charactersByKey.get(input.knownCharacterKey()),
                    input.knows(), blankToNull(input.relationshipLabel()), blankToNull(input.viewOfCharacter())
            ));
            for (String factKey : safe(input.relatedFactKeys())) {
                relationshipFactRepository.save(new RelationshipFactLink(relationship, factsByKey.get(factKey)));
            }
            for (RelationshipEventInput link : safe(input.relatedEvents())) {
                relationshipEventRepository.save(new RelationshipEventLink(
                        relationship, eventsByKey.get(link.eventKey()), blankToNull(link.interpretation())
                ));
            }
        }
        Map<String, GameStateDefinition> statesByKey = states.stream()
                .map(input -> gameStateRepository.save(new GameStateDefinition(
                        version, required(input.key(), "Game state key"), input.stateNumber()
                )))
                .collect(Collectors.toMap(GameStateDefinition::getKey, Function.identity()));
        for (StateInput input : states) {
            GameStateDefinition state = statesByKey.get(input.key());
            state.setUnlockedEvidence(safe(input.willUnlockEvidenceKeys()).stream()
                    .map(evidenceByKey::get)
                    .collect(Collectors.toCollection(java.util.LinkedHashSet::new)));
            gameStateRepository.save(state);
            if (!text(input.parentKey()).isBlank()) {
                gameStateTransitionRepository.save(new GameStateTransition(
                        version, statesByKey.get(input.parentKey()), state,
                        eventsByKey.get(input.eventKey()), input.childOrder()
                ));
            }
        }
        for (RuleInput input : rules) {
            RuleDefinition rule = ruleRepository.save(new RuleDefinition(
                    version, required(input.key(), "Rule key"), input.name(), input.condition(),
                    input.enabled(), input.evaluationOrder()
            ));
            for (ActionInput action : safe(input.actions()).stream()
                    .sorted(Comparator.comparingInt(ActionInput::actionOrder)).toList()) {
                String type = action.actionType().toUpperCase(Locale.ROOT);
                UUID targetId = "UNLOCK_EVIDENCE".equals(type)
                        ? evidenceByKey.get(action.targetKey()).getId()
                        : "DISCOVER_FACT".equals(type) ? factsByKey.get(action.targetKey()).getId() : null;
                Map<String, Object> configuration = new LinkedHashMap<>(map(action.configuration()));
                if ("UNLOCK_EVIDENCE".equals(type)) configuration.put("evidenceKey", action.targetKey());
                if ("DISCOVER_FACT".equals(type)) configuration.put("factKey", action.targetKey());
                ruleActionRepository.save(new RuleAction(
                        rule, action.actionOrder(), type, blankToNull(action.targetType()), targetId, configuration
                ));
            }
        }
    }

    private void cloneContent(StoryVersion source, StoryVersion target) {
        StoryDocument document = toDocument(source.getStory(), source, source.getStory().getCreatedBy().getId());
        replaceContent(
                target,
                document.characters().stream().map(this::toInput).toList(),
                document.facts().stream().map(this::toInput).toList(),
                document.evidence().stream().map(this::toInput).toList(),
                document.timeline().stream().map(this::toInput).toList(),
                document.events().stream().map(this::toInput).toList(),
                document.relationships().stream().map(this::toInput).toList(),
                document.states().stream().map(this::toInput).toList(),
                document.rules().stream().map(this::toInput).toList()
        );
    }

    private StoryDocument toDocument(Story story, StoryVersion version, UUID creatorId) {
        List<Fact> facts = factRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId());
        List<DetectiveCharacter> characters = characterRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId());
        List<Evidence> evidence = evidenceRepository.findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId());
        Map<UUID, String> evidenceKeys = evidence.stream().collect(Collectors.toMap(Evidence::getId, Evidence::getKey));
        Map<UUID, String> factKeys = facts.stream().collect(Collectors.toMap(Fact::getId, Fact::getKey));
        List<CharacterDocument> characterDocuments = characters.stream().map(character -> {
            List<CharacterFact> links = characterFactRepository.findAllByCharacter_Id(character.getId());
            return new CharacterDocument(
                    character.getId(), character.getKey(), character.getName(), character.getInitials(), character.getType(),
                    character.getRelationshipLabel(),
                    character.isDialogueAvailable(),
                    character.getPublicDescription(), character.getPersonality(), character.getHiddenBackground(),
                    character.getOpeningMessage(), character.getPromptMarkdown(), character.getTimelineMarkdown(),
                    character.getDemoReply(), character.getSortOrder(),
                    links.stream().map(link -> link.getFact().getKey()).toList(),
                    links.stream().filter(CharacterFact::isMayReveal).map(link -> link.getFact().getKey()).toList(),
                    links.stream().filter(CharacterFact::isMayReveal)
                            .filter(link -> !link.getRevealCondition().isEmpty())
                            .collect(Collectors.toMap(
                                    link -> link.getFact().getKey(), CharacterFact::getRevealCondition,
                                    (left, right) -> left, LinkedHashMap::new
                            )),
                    character.getPriorStatementEvidence() == null
                            ? null : character.getPriorStatementEvidence().getKey()
            );
        }).toList();
        List<EvidenceDocument> evidenceDocuments = evidence.stream().map(item -> new EvidenceDocument(
                item.getId(), item.getKey(), item.getTitle(), item.getDescription(), item.getType(),
                item.getContentMarkdown(), item.getFileUrl(), item.isInitialVisible(), item.getSortOrder(),
                evidenceFactRepository.findAllByEvidence_Id(item.getId()).stream()
                        .map(link -> link.getFact().getKey()).toList(),
                item.getRelatedCharacters().stream().map(DetectiveCharacter::getKey).sorted().toList()
        )).toList();
        List<GameStateDefinition> storedStates = gameStateRepository
                .findAllByStoryVersion_IdOrderByStateNumberAsc(version.getId());
        Map<UUID, GameStateTransition> incomingTransitions = gameStateTransitionRepository
                .findAllByStoryVersion_IdOrderByChildOrderAsc(version.getId()).stream()
                .collect(Collectors.toMap(transition -> transition.getTargetState().getId(), Function.identity()));
        List<StateDocument> stateDocuments = storedStates.isEmpty()
                ? List.of(new StateDocument(null, "state-1", 1, null, null, 0, List.of()))
                : storedStates.stream().map(state -> {
                    GameStateTransition transition = incomingTransitions.get(state.getId());
                    return new StateDocument(
                            state.getId(), state.getKey(), state.getStateNumber(),
                            transition == null ? null : transition.getSourceState().getKey(),
                            transition == null ? null : transition.getEvent().getKey(),
                            transition == null ? 0 : transition.getChildOrder(),
                            state.getUnlockedEvidence().stream().map(Evidence::getKey).sorted().toList()
                    );
                }).toList();
        List<RuleDocument> rules = ruleRepository.findAllByStoryVersion_IdOrderByEvaluationOrderAsc(version.getId())
                .stream().map(rule -> new RuleDocument(
                        rule.getId(), rule.getKey(), rule.getName(), rule.getCondition(), rule.isEnabled(),
                        rule.getEvaluationOrder(), ruleActionRepository.findAllByRule_IdOrderByActionOrderAsc(rule.getId())
                        .stream().map(action -> new ActionDocument(
                                action.getId(), action.getActionOrder(), action.getActionType(), action.getTargetType(),
                                targetKey(action, evidenceKeys, factKeys), action.getConfiguration()
                        )).toList()
                )).toList();
        return new StoryDocument(
                story.getId(), story.getTitle(), story.getDescription(), isSample(story), isOwnedBy(story, creatorId),
                new VersionDocument(
                        version.getId(), version.getVersionNumber(), version.getStatus(), version.getIntroMarkdown(),
                        version.getSettingMarkdown(), version.getSocialNormsMarkdown(), version.getWorldRulesMarkdown(),
                        version.getInitialPublicFactsMarkdown(), version.getResearchNotesMarkdown(), version.getDateline(),
                        version.getLocationLabel(), version.getVictimName(), version.getIncidentLocation(),
                        version.getIncidentWindow(),
                        version.getTimelineStartDate() == null ? null : version.getTimelineStartDate().toString(),
                        version.getPublishedAt()
                ),
                characterDocuments,
                facts.stream().map(item -> new FactDocument(
                        item.getId(), item.getKey(), item.getTitle(), item.getDescription(), !item.isHidden(),
                        item.getRelatedCharacters().stream().map(DetectiveCharacter::getKey).sorted().toList()
                )).toList(),
                evidenceDocuments,
                timelineRepository.findAllByStoryVersion_IdAndEventKindOrderBySortOrderAsc(
                                version.getId(), "TIMELINE"
                        ).stream()
                        .map(item -> new TimelineDocument(
                                item.getId(), item.getKey(), item.getTitle(), item.getDescription(), item.getLocationLabel(),
                                item.getOccurredAt() == null ? null : item.getOccurredAt().toString(),
                                item.getEndAt() == null ? null : item.getEndAt().toString(),
                                item.getDisplayTime(), item.getSortOrder(),
                                item.getCharacters().stream().map(DetectiveCharacter::getKey).sorted().toList(),
                                item.isPubliclyKnown(), toKnowledgeDocuments(item)
                        )).toList(),
                timelineRepository.findAllByStoryVersion_IdAndEventKindOrderByEventDateAscEventTimeAscSortOrderAsc(
                                version.getId(), "HISTORICAL"
                        ).stream()
                        .map(item -> new EventDocument(
                                item.getId(), item.getKey(), item.getEventDate().toString(),
                                item.getEventTime() == null ? null : item.getEventTime().toString(),
                                item.getTitle(), item.getDescription(), item.getSortOrder(),
                                item.getCharacters().stream().map(DetectiveCharacter::getKey).sorted().toList(),
                                item.isPubliclyKnown(), toKnowledgeDocuments(item)
                        )).toList(),
                relationshipRepository.findAllByStoryVersion_Id(version.getId()).stream()
                        .sorted(Comparator.comparing((CharacterRelationship item) -> item.getKnower().getKey())
                                .thenComparing(item -> item.getKnownCharacter().getKey()))
                        .map(item -> new RelationshipDocument(
                                item.getId(), item.getKnower().getKey(), item.getKnownCharacter().getKey(),
                                item.isKnows(), item.getRelationshipLabel(), item.getViewOfCharacter(),
                                relationshipFactRepository.findAllByRelationship_Id(item.getId()).stream()
                                        .map(link -> link.getFact().getKey()).sorted().toList(),
                                relationshipEventRepository.findAllByRelationship_Id(item.getId()).stream()
                                        .sorted(Comparator.comparing(link -> link.getEvent().getKey()))
                                        .map(link -> new RelationshipEventDocument(
                                                link.getEvent().getKey(), link.getInterpretation()
                                        )).toList()
                        )).toList(),
                stateDocuments,
                rules
        );
    }

    private String targetKey(RuleAction action, Map<UUID, String> evidence, Map<UUID, String> facts) {
        if (action.getTargetId() == null) return null;
        return "FACT".equalsIgnoreCase(action.getTargetType()) || "DISCOVER_FACT".equals(action.getActionType())
                ? facts.get(action.getTargetId()) : evidence.get(action.getTargetId());
    }

    private VersionInput toInput(VersionDocument value) {
        return new VersionInput(
                value.introMarkdown(), value.settingMarkdown(), value.socialNormsMarkdown(), value.worldRulesMarkdown(),
                value.initialPublicFactsMarkdown(), value.researchNotesMarkdown(),
                value.dateline(), value.locationLabel(), value.victimName(), value.incidentLocation(),
                value.incidentWindow(), value.timelineStartDate()
        );
    }

    private CharacterInput toInput(CharacterDocument value) {
        return new CharacterInput(
                value.key(), value.name(), value.initials(), value.type(), value.relationshipLabel(),
                value.dialogueAvailable(),
                value.publicDescription(), value.personality(),
                value.hiddenBackground(), value.openingMessage(), value.promptMarkdown(), value.timelineMarkdown(),
                value.demoReply(), value.sortOrder(), value.knownFactKeys(), value.revealableFactKeys(),
                value.factRevealConditions(),
                value.priorStatementEvidenceKey()
        );
    }

    private FactInput toInput(FactDocument value) {
        return new FactInput(
                value.key(), value.title(), value.description(), value.publiclyKnown(), value.relatedCharacterKeys()
        );
    }

    private EvidenceInput toInput(EvidenceDocument value) {
        return new EvidenceInput(
                value.key(), value.title(), value.description(), value.type(), value.contentMarkdown(), value.fileUrl(),
                value.initialVisible(), value.sortOrder(), value.relatedFactKeys(), value.relatedCharacterKeys()
        );
    }

    private TimelineInput toInput(TimelineDocument value) {
        return new TimelineInput(
                value.key(), value.title(), value.description(), value.locationLabel(), value.occurredAt(), value.endAt(),
                value.displayTime(), value.sortOrder(), value.characterKeys(),
                value.publiclyKnown(), value.knowledge().stream().map(item -> new EventKnowledgeInput(
                        item.characterKey(), item.concealed(), item.coverStory(), item.revealCondition()
                )).toList()
        );
    }

    private EventInput toInput(EventDocument value) {
        return new EventInput(
                value.key(), value.date(), value.time(), value.title(), value.description(), value.sortOrder(),
                value.characterKeys(), value.publiclyKnown(), value.knowledge().stream().map(item -> new EventKnowledgeInput(
                        item.characterKey(), item.concealed(), item.coverStory(), item.revealCondition()
                )).toList()
        );
    }

    private RelationshipInput toInput(RelationshipDocument value) {
        return new RelationshipInput(
                value.knowerCharacterKey(), value.knownCharacterKey(), value.knows(), value.relationshipLabel(),
                value.viewOfCharacter(), value.relatedFactKeys(), value.relatedEvents().stream()
                        .map(link -> new RelationshipEventInput(link.eventKey(), link.interpretation())).toList()
        );
    }

    private void recordKnownEvent(
            String eventKey, boolean publiclyKnown, List<EventKnowledgeInput> knowledge,
            Set<String> characterKeys, Map<String, Set<String>> knownEventsByCharacter
    ) {
        if (publiclyKnown) characterKeys.forEach(key -> knownEventsByCharacter
                .computeIfAbsent(key, ignored -> new HashSet<>()).add(eventKey));
        safe(knowledge).forEach(item -> knownEventsByCharacter
                .computeIfAbsent(item.characterKey(), ignored -> new HashSet<>()).add(eventKey));
    }

    private List<EventKnowledgeDocument> toKnowledgeDocuments(StoryEvent event) {
        return eventKnowledgeRepository.findAllByEvent_Id(event.getId()).stream()
                .sorted(Comparator.comparing(item -> item.getCharacter().getKey()))
                .map(item -> new EventKnowledgeDocument(
                        item.getCharacter().getKey(), item.isConcealed(), item.getCoverStory(),
                        item.getRevealCondition()
                )).toList();
    }

    private StateInput toInput(StateDocument value) {
        return new StateInput(
                value.key(), value.stateNumber(), value.parentKey(), value.eventKey(),
                value.childOrder(), value.willUnlockEvidenceKeys()
        );
    }

    private RuleInput toInput(RuleDocument value) {
        return new RuleInput(
                value.key(), value.name(), value.condition(), value.enabled(), value.evaluationOrder(),
                value.actions().stream().map(action -> new ActionInput(
                        action.actionOrder(), action.actionType(), action.targetType(), action.targetKey(), action.configuration()
                )).toList()
        );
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
            throw invalid("Only the story's creator can change it.");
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

    private Set<String> uniqueKeys(List<String> values, String label) {
        Set<String> result = new HashSet<>();
        for (String value : values) {
            String key = required(value, capitalize(label) + " key");
            if (!result.add(key)) throw invalid("Duplicate " + label + " key: " + key);
        }
        return result;
    }

    private List<FactInput> withGeneratedFactKeys(List<FactInput> facts) {
        return facts.stream().map(item -> text(item.key()).isBlank()
                ? new FactInput(
                        "fact-" + UUID.randomUUID(), item.title(), item.description(), item.publiclyKnown(),
                        item.relatedCharacterKeys()
                )
                : item
        ).toList();
    }

    private List<StateInput> ensureRootState(List<StateInput> states) {
        return states.isEmpty()
                ? List.of(new StateInput("state-1", 1, null, null, 0, List.of()))
                : states;
    }

    private void visitStateTree(
            String stateKey, Map<String, List<String>> childrenByParent, Set<String> visited
    ) {
        if (!visited.add(stateKey)) return;
        for (String childKey : childrenByParent.getOrDefault(stateKey, List.of())) {
            visitStateTree(childKey, childrenByParent, visited);
        }
    }

    private String normalizedCharacterType(String value) {
        String type = text(value).toUpperCase(Locale.ROOT);
        return type.isBlank() ? "WITNESS" : type;
    }

    private void requireReferences(List<String> values, Set<String> allowed, String label) {
        for (String value : safe(values)) {
            if (!allowed.contains(value)) throw invalid("Unknown " + label + ": " + value);
        }
    }

    private void validateEventKnowledge(
            String eventLabel,
            List<EventKnowledgeInput> knowledge,
            Set<String> characterKeys,
            Set<String> evidenceKeys,
            Set<String> factKeys
    ) {
        Set<String> knownBy = new HashSet<>();
        for (EventKnowledgeInput item : safe(knowledge)) {
            String characterKey = required(item.characterKey(), "Known-by character for " + eventLabel);
            if (!characterKeys.contains(characterKey)) {
                throw invalid("Unknown " + eventLabel + " known-by character: " + characterKey);
            }
            if (!knownBy.add(characterKey)) {
                throw invalid("Duplicate known-by character " + characterKey + " for " + eventLabel + ".");
            }
            if (item.concealed()) {
                required(item.coverStory(), "Cover story for " + characterKey + " in " + eventLabel);
                validateRevealCondition(
                        map(item.revealCondition()), eventLabel + " concealment for " + characterKey,
                        evidenceKeys, factKeys
                );
            }
        }
    }

    private void saveEventKnowledge(
            StoryEvent event, List<EventKnowledgeInput> knowledge,
            Map<String, DetectiveCharacter> charactersByKey
    ) {
        for (EventKnowledgeInput item : safe(knowledge)) {
            eventKnowledgeRepository.save(new EventCharacterKnowledge(
                    event, charactersByKey.get(item.characterKey()), item.concealed(),
                    item.concealed() ? blankToNull(item.coverStory()) : null,
                    item.concealed() ? normalizeRevealCondition(map(item.revealCondition())) : Map.of()
            ));
        }
    }

    private void validateRevealCondition(
            Map<String, Object> condition,
            String label,
            Set<String> evidenceKeys,
            Set<String> factKeys
    ) {
        if (condition.isEmpty()) return;
        String type = String.valueOf(condition.getOrDefault("type", "")).toUpperCase(Locale.ROOT);
        if (!REVEAL_CONDITION_TYPES.contains(type) || !conditionEvaluator.isSupported(condition)) {
            throw invalid("Unsupported or incomplete reveal condition for " + label + ".");
        }
        if ("EVIDENCE_PRESENTED".equals(type) || "EVIDENCE_DISCOVERED".equals(type)) {
            String key = conditionReference(condition, "evidenceKey", "evidenceId", "key");
            if (!evidenceKeys.contains(key)) {
                throw invalid("Unknown evidence " + key + " in reveal condition for " + label + ".");
            }
        } else if ("FACT_DISCOVERED".equals(type)) {
            String key = conditionReference(condition, "factKey", "factId", "key");
            if (!factKeys.contains(key)) {
                throw invalid("Unknown fact " + key + " in reveal condition for " + label + ".");
            }
        } else if ("MESSAGE_CONTAINS_ANY".equals(type)) {
            Object keywords = condition.get("keywords");
            if (!(keywords instanceof List<?> values)
                    || values.stream().map(String::valueOf).noneMatch(value -> !value.isBlank())) {
                throw invalid("At least one keyword is required in reveal condition for " + label + ".");
            }
        }
    }

    private Map<String, Object> normalizeRevealCondition(Map<String, Object> condition) {
        if (condition.isEmpty()) return Map.of();
        Map<String, Object> normalized = new LinkedHashMap<>(condition);
        normalized.put("type", String.valueOf(condition.get("type")).trim().toUpperCase(Locale.ROOT));
        if (normalized.get("keywords") instanceof List<?> values) {
            normalized.put("keywords", values.stream()
                    .map(String::valueOf).map(String::trim).filter(value -> !value.isBlank()).distinct().toList());
        }
        return normalized;
    }

    private String conditionReference(Map<String, Object> condition, String... keys) {
        for (String key : keys) {
            Object value = condition.get(key);
            if (value != null && !String.valueOf(value).isBlank()) return String.valueOf(value).trim();
        }
        return "";
    }

    private Instant parseInstant(String value) {
        if (text(value).isBlank()) return null;
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Timeline occurredAt must be an ISO-8601 instant: " + value);
        }
    }

    private LocalDate parseDate(String value) {
        if (text(value).isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Timeline start day must be a valid date.");
        }
    }

    private LocalDate parseEventDate(String value) {
        String date = required(value, "Event date");
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException exception) {
            throw invalid("Event date must be a valid ISO-8601 date.");
        }
    }

    private LocalTime parseEventTime(String value) {
        if (text(value).isBlank()) return null;
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw invalid("Event time must be a valid 24-hour time.");
        }
    }

    private boolean isSample(Story story) {
        return SAMPLE_STORY_SLUGS.contains(story.getSlug());
    }

    private VersionInput emptyVersion() {
        return new VersionInput(null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private Map<String, Object> map(Map<String, Object> value) {
        return value == null ? Map.of() : value;
    }

    private Map<String, Map<String, Object>> factRevealConditions(
            Map<String, Map<String, Object>> value
    ) {
        return value == null ? Map.of() : value;
    }

    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private void rejectNullEntries(List<?> values, String label) {
        if (values != null && values.stream().anyMatch(value -> value == null)) {
            throw invalid(label + " cannot contain null entries.");
        }
    }

    private String required(String value, String label) {
        if (value == null || value.isBlank()) throw invalid(label + " is required.");
        return value.trim();
    }

    private String text(String value) {
        return value == null ? "" : value.trim();
    }

    private String blankToNull(String value) {
        return text(value).isBlank() ? null : value.trim();
    }

    private String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private InvalidCreatorDocumentException invalid(String message) {
        return new InvalidCreatorDocumentException(message);
    }
}
