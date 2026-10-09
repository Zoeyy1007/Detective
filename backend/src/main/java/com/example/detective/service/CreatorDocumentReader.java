package com.example.detective.service;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.model.CharacterFact;
import com.example.detective.model.CharacterRelationship;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.Fact;
import com.example.detective.model.GameStateDefinition;
import com.example.detective.model.GameStateTransition;
import com.example.detective.model.RuleAction;
import com.example.detective.model.Story;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class CreatorDocumentReader {
    private final FactRepository factRepository;
    private final CharacterRepository characterRepository;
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

    public CreatorDocumentReader(
            FactRepository factRepository,
            CharacterRepository characterRepository,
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
            RuleActionRepository ruleActionRepository
    ) {
        this.factRepository = factRepository;
        this.characterRepository = characterRepository;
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
    }

    StoryDocument toDocument(Story story, StoryVersion version, boolean sample, boolean owned) {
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
                    character.getRelationshipLabel(), character.isDialogueAvailable(), character.getPublicDescription(),
                    character.getPersonality(), character.getHiddenBackground(), character.getOpeningMessage(),
                    character.getPromptMarkdown(), character.getTimelineMarkdown(), character.getDemoReply(),
                    character.getSortOrder(), links.stream().map(link -> link.getFact().getKey()).toList(),
                    links.stream().filter(CharacterFact::isMayReveal).map(link -> link.getFact().getKey()).toList(),
                    links.stream().filter(CharacterFact::isMayReveal)
                            .filter(link -> !link.getRevealCondition().isEmpty())
                            .collect(Collectors.toMap(
                                    link -> link.getFact().getKey(), CharacterFact::getRevealCondition,
                                    (left, right) -> left, java.util.LinkedHashMap::new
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
                ? List.of(new StateDocument(null, "state-1", 1, null, null, null, null, 0, List.of()))
                : storedStates.stream().map(state -> {
                    GameStateTransition transition = incomingTransitions.get(state.getId());
                    return new StateDocument(
                            state.getId(), state.getKey(), state.getStateNumber(),
                            transition == null ? null : transition.getSourceState().getKey(),
                            transition == null || transition.getEvent() == null ? null : transition.getEvent().getKey(),
                            transition == null || transition.getAskedCharacter() == null
                                    ? null : transition.getAskedCharacter().getKey(),
                            transition == null ? null : transition.getAskedAboutKeyword(),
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
                story.getId(), story.getTitle(), story.getDescription(), sample, owned,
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
                eventRepository.findAllByStoryVersion_IdAndEventKindOrderBySortOrderAsc(version.getId(), "TIMELINE")
                        .stream().map(item -> new TimelineDocument(
                                item.getId(), item.getKey(), item.getTitle(), item.getDescription(), item.getLocationLabel(),
                                item.getOccurredAt() == null ? null : item.getOccurredAt().toString(),
                                item.getEndAt() == null ? null : item.getEndAt().toString(),
                                item.getDisplayTime(), item.getSortOrder(),
                                item.getCharacters().stream().map(DetectiveCharacter::getKey).sorted().toList(),
                                item.isPubliclyKnown(), toKnowledgeDocuments(item)
                        )).toList(),
                eventRepository.findAllByStoryVersion_IdAndEventKindOrderByEventDateAscEventTimeAscSortOrderAsc(
                                version.getId(), "HISTORICAL")
                        .stream().map(item -> new EventDocument(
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

    private List<EventKnowledgeDocument> toKnowledgeDocuments(StoryEvent event) {
        return eventKnowledgeRepository.findAllByEvent_Id(event.getId()).stream()
                .sorted(Comparator.comparing(item -> item.getCharacter().getKey()))
                .map(item -> new EventKnowledgeDocument(
                        item.getCharacter().getKey(), item.isConcealed(), item.getCoverStory(), item.getRevealCondition()
                )).toList();
    }

    VersionInput toInput(VersionDocument value) {
        return new VersionInput(
                value.introMarkdown(), value.settingMarkdown(), value.socialNormsMarkdown(), value.worldRulesMarkdown(),
                value.initialPublicFactsMarkdown(), value.researchNotesMarkdown(), value.dateline(), value.locationLabel(),
                value.victimName(), value.incidentLocation(), value.incidentWindow(), value.timelineStartDate()
        );
    }

    CharacterInput toInput(CharacterDocument value) {
        return new CharacterInput(
                value.key(), value.name(), value.initials(), value.type(), value.relationshipLabel(),
                value.dialogueAvailable(), value.publicDescription(), value.personality(), value.hiddenBackground(),
                value.openingMessage(), value.promptMarkdown(), value.timelineMarkdown(), value.demoReply(),
                value.sortOrder(), value.knownFactKeys(), value.revealableFactKeys(), value.factRevealConditions(),
                value.priorStatementEvidenceKey()
        );
    }

    FactInput toInput(FactDocument value) {
        return new FactInput(value.key(), value.title(), value.description(), value.publiclyKnown(),
                value.relatedCharacterKeys());
    }

    EvidenceInput toInput(EvidenceDocument value) {
        return new EvidenceInput(
                value.key(), value.title(), value.description(), value.type(), value.contentMarkdown(), value.fileUrl(),
                value.initialVisible(), value.sortOrder(), value.relatedFactKeys(), value.relatedCharacterKeys()
        );
    }

    TimelineInput toInput(TimelineDocument value) {
        return new TimelineInput(
                value.key(), value.title(), value.description(), value.locationLabel(), value.occurredAt(), value.endAt(),
                value.displayTime(), value.sortOrder(), value.characterKeys(), value.publiclyKnown(),
                value.knowledge().stream().map(item -> new EventKnowledgeInput(
                        item.characterKey(), item.concealed(), item.coverStory(), item.revealCondition()
                )).toList()
        );
    }

    EventInput toInput(EventDocument value) {
        return new EventInput(
                value.key(), value.date(), value.time(), value.title(), value.description(), value.sortOrder(),
                value.characterKeys(), value.publiclyKnown(), value.knowledge().stream().map(item -> new EventKnowledgeInput(
                        item.characterKey(), item.concealed(), item.coverStory(), item.revealCondition()
                )).toList()
        );
    }

    RelationshipInput toInput(RelationshipDocument value) {
        return new RelationshipInput(
                value.knowerCharacterKey(), value.knownCharacterKey(), value.knows(), value.relationshipLabel(),
                value.viewOfCharacter(), value.relatedFactKeys(), value.relatedEvents().stream()
                        .map(link -> new RelationshipEventInput(link.eventKey(), link.interpretation())).toList()
        );
    }

    StateInput toInput(StateDocument value) {
        return new StateInput(value.key(), value.stateNumber(), value.parentKey(), value.eventKey(),
                value.askedCharacterKey(), value.askedAboutKeyword(), value.childOrder(),
                value.willUnlockEvidenceKeys());
    }

    RuleInput toInput(RuleDocument value) {
        return new RuleInput(
                value.key(), value.name(), value.condition(), value.enabled(), value.evaluationOrder(),
                value.actions().stream().map(action -> new ActionInput(
                        action.actionOrder(), action.actionType(), action.targetType(), action.targetKey(),
                        action.configuration()
                )).toList()
        );
    }
}
