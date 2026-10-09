package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.model.CharacterFact;
import com.example.detective.model.CharacterRelationship;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.EvidenceFact;
import com.example.detective.model.EventCharacterKnowledge;
import com.example.detective.model.Fact;
import com.example.detective.model.GameStateDefinition;
import com.example.detective.model.GameStateTransition;
import com.example.detective.model.RelationshipEventLink;
import com.example.detective.model.RelationshipFactLink;
import com.example.detective.model.RuleAction;
import com.example.detective.model.RuleDefinition;
import com.example.detective.model.StoryEvent;
import com.example.detective.model.StoryVersion;
import com.example.detective.repository.CharacterFactRepository;
import com.example.detective.repository.CharacterRelationshipRepository;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.EvidenceFactRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.EventCharacterKnowledgeRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.GameStateRepository;
import com.example.detective.repository.GameStateTransitionRepository;
import com.example.detective.repository.RelationshipEventLinkRepository;
import com.example.detective.repository.RelationshipFactLinkRepository;
import com.example.detective.repository.RuleActionRepository;
import com.example.detective.repository.RuleRepository;
import com.example.detective.repository.StoryEventRepository;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CreatorContentWriter {
    private final CharacterRepository characterRepository;
    private final FactRepository factRepository;
    private final EvidenceRepository evidenceRepository;
    private final StoryEventRepository eventRepository;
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
    private final CreatorDocumentValidator validator;

    public CreatorContentWriter(
            CharacterRepository characterRepository,
            FactRepository factRepository,
            EvidenceRepository evidenceRepository,
            StoryEventRepository eventRepository,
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
            CreatorDocumentValidator validator
    ) {
        this.characterRepository = characterRepository;
        this.factRepository = factRepository;
        this.evidenceRepository = evidenceRepository;
        this.eventRepository = eventRepository;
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
        this.validator = validator;
    }

    void initializeVersion(StoryVersion version) {
        gameStateRepository.save(new GameStateDefinition(version, "state-1", 1));
    }

    void completeRelationshipMap(StoryVersion version) {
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

    void replaceContent(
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
        eventRepository.deleteAllByStoryVersion_Id(versionId);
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
                    version, validator.required(item.key(), "Fact key"), item.title(),
                    validator.blankToNull(item.description()),
                    item.publiclyKnown() ? "PUBLIC_KNOWLEDGE" : "PRIVATE_KNOWLEDGE",
                    !item.publiclyKnown(), index
            ));
            factsByKey.put(fact.getKey(), fact);
        }
        Map<String, Evidence> evidenceByKey = evidence.stream().map(item -> evidenceRepository.save(new Evidence(
                version, validator.required(item.key(), "Evidence key"), item.title(), item.description(),
                validator.blankToNull(item.type()), item.contentMarkdown(), item.fileUrl(), item.initialVisible(),
                item.sortOrder()
        ))).collect(Collectors.toMap(Evidence::getKey, Function.identity()));
        for (EvidenceInput input : evidence) {
            for (String factKey : validator.safe(input.relatedFactKeys())) {
                evidenceFactRepository.save(new EvidenceFact(
                        evidenceByKey.get(input.key()), factsByKey.get(factKey), "SUPPORTS"
                ));
            }
        }
        Map<String, DetectiveCharacter> charactersByKey = characters.stream()
                .map(item -> characterRepository.save(new DetectiveCharacter(
                        version, validator.required(item.key(), "Character key"), item.name(), item.initials(),
                        validator.normalizedCharacterType(item.type()),
                        "OTHER".equals(validator.normalizedCharacterType(item.type()))
                                ? validator.blankToNull(item.relationshipLabel()) : null,
                        item.dialogueAvailable(), item.publicDescription(), item.personality(), item.hiddenBackground(),
                        item.openingMessage(), item.promptMarkdown(), item.timelineMarkdown(), item.demoReply(),
                        item.sortOrder()
                ))).collect(Collectors.toMap(DetectiveCharacter::getKey, Function.identity()));
        for (FactInput input : facts) {
            Set<DetectiveCharacter> relatedCharacters = validator.safe(input.relatedCharacterKeys()).stream()
                    .map(charactersByKey::get).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            Fact fact = factsByKey.get(input.key());
            fact.setRelatedCharacters(relatedCharacters);
            factRepository.save(fact);
        }
        for (EvidenceInput input : evidence) {
            Set<DetectiveCharacter> relatedCharacters = validator.safe(input.relatedCharacterKeys()).stream()
                    .map(charactersByKey::get).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
            Evidence relatedEvidence = evidenceByKey.get(input.key());
            relatedEvidence.setRelatedCharacters(relatedCharacters);
            evidenceRepository.save(relatedEvidence);
        }
        for (CharacterInput input : characters) {
            String priorStatementKey = validator.text(input.priorStatementEvidenceKey());
            if (!priorStatementKey.isBlank()) {
                DetectiveCharacter character = charactersByKey.get(input.key());
                character.setPriorStatementEvidence(evidenceByKey.get(priorStatementKey));
                characterRepository.save(character);
            }
            Set<String> revealable = new HashSet<>(validator.safe(input.revealableFactKeys()));
            Set<String> known = new HashSet<>(validator.safe(input.knownFactKeys()));
            Map<String, Map<String, Object>> revealConditions =
                    validator.factRevealConditions(input.factRevealConditions());
            known.addAll(revealable);
            for (String factKey : known) {
                characterFactRepository.save(new CharacterFact(
                        charactersByKey.get(input.key()), factsByKey.get(factKey), "KNOWN",
                        revealable.contains(factKey),
                        validator.normalizeRevealCondition(revealConditions.getOrDefault(factKey, Map.of()))
                ));
            }
        }
        Map<String, StoryEvent> eventsByKey = new LinkedHashMap<>();
        for (TimelineInput input : timeline) {
            StoryEvent savedEvent = eventRepository.save(new StoryEvent(
                    version, validator.safe(input.characterKeys()).stream().map(charactersByKey::get).toList(), null,
                    validator.required(input.key(), "Timeline event key"), input.title(), input.description(),
                    validator.blankToNull(input.locationLabel()), validator.parseInstant(input.occurredAt()),
                    validator.parseInstant(input.endAt()), input.displayTime(), input.sortOrder(), input.publiclyKnown(),
                    "TIMELINE", null, null
            ));
            saveEventKnowledge(savedEvent, input.knowledge(), charactersByKey);
            eventsByKey.put(savedEvent.getKey(), savedEvent);
        }
        for (EventInput input : events) {
            StoryEvent savedEvent = eventRepository.save(new StoryEvent(
                    version, validator.safe(input.characterKeys()).stream().map(charactersByKey::get).toList(), null,
                    validator.required(input.key(), "Event key"), input.title(),
                    validator.blankToNull(input.description()), null, null, null, null, input.sortOrder(),
                    input.publiclyKnown(), "HISTORICAL", validator.parseEventDate(input.date()),
                    validator.parseEventTime(input.time())
            ));
            saveEventKnowledge(savedEvent, input.knowledge(), charactersByKey);
            eventsByKey.put(savedEvent.getKey(), savedEvent);
        }
        for (RelationshipInput input : relationships) {
            CharacterRelationship relationship = relationshipRepository.save(new CharacterRelationship(
                    version, charactersByKey.get(input.knowerCharacterKey()),
                    charactersByKey.get(input.knownCharacterKey()), input.knows(),
                    validator.blankToNull(input.relationshipLabel()), validator.blankToNull(input.viewOfCharacter())
            ));
            for (String factKey : validator.safe(input.relatedFactKeys())) {
                relationshipFactRepository.save(new RelationshipFactLink(relationship, factsByKey.get(factKey)));
            }
            for (RelationshipEventInput link : validator.safe(input.relatedEvents())) {
                relationshipEventRepository.save(new RelationshipEventLink(
                        relationship, eventsByKey.get(link.eventKey()), validator.blankToNull(link.interpretation())
                ));
            }
        }
        Map<String, GameStateDefinition> statesByKey = states.stream()
                .map(input -> gameStateRepository.save(new GameStateDefinition(
                        version, validator.required(input.key(), "Game state key"), input.stateNumber()
                ))).collect(Collectors.toMap(GameStateDefinition::getKey, Function.identity()));
        for (StateInput input : states) {
            GameStateDefinition state = statesByKey.get(input.key());
            state.setUnlockedEvidence(validator.safe(input.willUnlockEvidenceKeys()).stream()
                    .map(evidenceByKey::get).collect(Collectors.toCollection(java.util.LinkedHashSet::new)));
            gameStateRepository.save(state);
            if (!validator.text(input.parentKey()).isBlank()) {
                gameStateTransitionRepository.save(new GameStateTransition(
                        version, statesByKey.get(input.parentKey()), state, eventsByKey.get(input.eventKey()),
                        charactersByKey.get(input.askedCharacterKey()), validator.blankToNull(input.askedAboutKeyword()),
                        input.childOrder()
                ));
            }
        }
        for (RuleInput input : rules) {
            RuleDefinition rule = ruleRepository.save(new RuleDefinition(
                    version, validator.required(input.key(), "Rule key"), input.name(), input.condition(),
                    input.enabled(), input.evaluationOrder()
            ));
            for (ActionInput action : validator.safe(input.actions()).stream()
                    .sorted(Comparator.comparingInt(ActionInput::actionOrder)).toList()) {
                String type = action.actionType().toUpperCase(Locale.ROOT);
                UUID targetId = "UNLOCK_EVIDENCE".equals(type)
                        ? evidenceByKey.get(action.targetKey()).getId()
                        : "DISCOVER_FACT".equals(type) ? factsByKey.get(action.targetKey()).getId() : null;
                Map<String, Object> configuration = new LinkedHashMap<>(validator.map(action.configuration()));
                if ("UNLOCK_EVIDENCE".equals(type)) configuration.put("evidenceKey", action.targetKey());
                if ("DISCOVER_FACT".equals(type)) configuration.put("factKey", action.targetKey());
                ruleActionRepository.save(new RuleAction(
                        rule, action.actionOrder(), type, validator.blankToNull(action.targetType()),
                        targetId, configuration
                ));
            }
        }
    }

    private void saveEventKnowledge(
            StoryEvent event, List<EventKnowledgeInput> knowledge,
            Map<String, DetectiveCharacter> charactersByKey
    ) {
        for (EventKnowledgeInput item : validator.safe(knowledge)) {
            eventKnowledgeRepository.save(new EventCharacterKnowledge(
                    event, charactersByKey.get(item.characterKey()), item.concealed(),
                    item.concealed() ? validator.blankToNull(item.coverStory()) : null,
                    item.concealed()
                            ? validator.normalizeRevealCondition(validator.map(item.revealCondition())) : Map.of()
            ));
        }
    }
}
