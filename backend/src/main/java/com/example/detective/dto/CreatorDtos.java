package com.example.detective.dto;

import com.example.detective.model.EvidenceCategory;
import com.example.detective.model.DiscoveryTextDeserializer;
import com.example.detective.model.EvidenceDiscoveryConfiguration.DisclosureCondition;
import com.example.detective.model.EvidenceDiscoveryConfiguration.RecordSearch;
import com.example.detective.model.EvidenceDiscoveryConfiguration.UnlockMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

public final class CreatorDtos {
    private CreatorDtos() {
    }

    public record StoryListItem(
            UUID id, String title, boolean sample, boolean owned, UUID versionId,
            int versionNumber, String versionStatus, Instant updatedAt
    ) {
    }

    public record CreateStoryRequest(String title) {
    }

    public record StoryDocument(
            UUID id, String title, String description, boolean sample, boolean owned,
            VersionDocument version, List<CharacterDocument> characters, List<FactDocument> facts,
            List<EvidenceDocument> evidence, List<TimelineDocument> timeline, List<EventDocument> events,
            List<RelationshipDocument> relationships, List<RuleDocument> rules
    ) {
    }

    public record SaveStoryDocument(
            String title, String description,
            VersionInput version, List<CharacterInput> characters, List<FactInput> facts,
            List<EvidenceInput> evidence, List<TimelineInput> timeline, List<EventInput> events,
            List<RelationshipInput> relationships, List<RuleInput> rules
    ) {
        public SaveStoryDocument(
                String title, String description, VersionInput version, List<CharacterInput> characters,
                List<FactInput> facts, List<EvidenceInput> evidence, List<TimelineInput> timeline,
                List<EventInput> events, List<RuleInput> rules
        ) {
            this(title, description, version, characters, facts, evidence, timeline, events, List.of(), rules);
        }
    }

    public record VersionDocument(
            UUID id, int versionNumber, String status, String introMarkdown,
            String settingMarkdown, String socialNormsMarkdown, String worldRulesMarkdown,
            String initialPublicFactsMarkdown, String researchNotesMarkdown,
            String dateline, String locationLabel, String victimName,
            String incidentLocation, String incidentWindow,
            String timelineStartDate, Instant publishedAt
    ) {
    }

    public record VersionInput(
            String introMarkdown, String settingMarkdown, String socialNormsMarkdown, String worldRulesMarkdown,
            String initialPublicFactsMarkdown, String researchNotesMarkdown,
            String dateline, String locationLabel, String victimName, String incidentLocation,
            String incidentWindow, String timelineStartDate
    ) {
    }

    public record CharacterDocument(
            UUID id, String key, String name, String initials, String type, String relationshipLabel,
            boolean dialogueAvailable, String publicDescription,
            String personality, String hiddenBackground, String openingMessage, String promptMarkdown,
            String timelineMarkdown, String demoReply, int sortOrder, List<String> knownFactKeys,
            List<String> revealableFactKeys, Map<String, Map<String, Object>> factRevealConditions,
            String priorStatementEvidenceKey
    ) {
    }

    public record CharacterInput(
            String key, String name, String initials, String type, String relationshipLabel,
            Boolean dialogueAvailable, String publicDescription,
            String personality, String hiddenBackground, String openingMessage, String promptMarkdown,
            String timelineMarkdown, String demoReply, int sortOrder, List<String> knownFactKeys,
            List<String> revealableFactKeys, Map<String, Map<String, Object>> factRevealConditions,
            String priorStatementEvidenceKey
    ) {
    }

    public record FactDocument(
            UUID id, String key, String title, String description, boolean publiclyKnown,
            List<String> relatedCharacterKeys
    ) {
    }

    public record FactInput(
            String key, String title, String description, boolean publiclyKnown,
            List<String> relatedCharacterKeys
    ) {
    }

    public record EvidenceDocument(
            UUID id, String key, String title, String description, String type, String contentMarkdown,
            String fileUrl, boolean initialVisible, int sortOrder, List<String> relatedFactKeys,
            List<String> relatedCharacterKeys, EvidenceCategory category,
            TestimonyDiscovery testimony, RecordSearch recordSearch
    ) {
    }

    public record EvidenceInput(
            String key, String title, String description, String type, String contentMarkdown,
            String fileUrl, boolean initialVisible, int sortOrder, List<String> relatedFactKeys,
            List<String> relatedCharacterKeys, EvidenceCategory category,
            TestimonyDiscovery testimony, RecordSearch recordSearch
    ) {
        public EvidenceInput(
                String key, String title, String description, String type, String contentMarkdown,
                String fileUrl, boolean initialVisible, int sortOrder, List<String> relatedFactKeys,
                List<String> relatedCharacterKeys
        ) {
            this(key, title, description, type, contentMarkdown, fileUrl, initialVisible, sortOrder,
                    relatedFactKeys, relatedCharacterKeys, null, null, null);
        }
    }

    public record TestimonyDiscovery(
            @JsonDeserialize(using = DiscoveryTextDeserializer.class) String characterKey,
            UnlockMode unlockMode, DisclosureCondition disclosureCondition
    ) {
    }

    public record TimelineDocument(
            UUID id, String key, String title, String description, String locationLabel,
            String occurredAt, String endAt, String displayTime, int sortOrder, List<String> characterKeys,
            boolean publiclyKnown, List<EventKnowledgeDocument> knowledge
    ) {
    }

    public record TimelineInput(
            String key, String title, String description, String locationLabel,
            String occurredAt, String endAt, String displayTime, int sortOrder, List<String> characterKeys,
            boolean publiclyKnown, List<EventKnowledgeInput> knowledge
    ) {
    }

    public record EventDocument(
            UUID id, String key, String date, String time, String title, String description,
            int sortOrder, List<String> characterKeys, boolean publiclyKnown,
            List<EventKnowledgeDocument> knowledge
    ) {
    }

    public record EventInput(
            String key, String date, String time, String title, String description,
            int sortOrder, List<String> characterKeys, boolean publiclyKnown,
            List<EventKnowledgeInput> knowledge
    ) {
    }

    public record EventKnowledgeDocument(
            String characterKey, boolean concealed, String coverStory, Map<String, Object> revealCondition
    ) {
    }

    public record EventKnowledgeInput(
            String characterKey, boolean concealed, String coverStory, Map<String, Object> revealCondition
    ) {
    }

    public record RelationshipDocument(
            UUID id, String knowerCharacterKey, String knownCharacterKey,
            boolean knows, String relationshipLabel, String viewOfCharacter,
            List<String> relatedFactKeys, List<RelationshipEventDocument> relatedEvents
    ) {
    }

    public record RelationshipInput(
            String knowerCharacterKey, String knownCharacterKey,
            boolean knows, String relationshipLabel, String viewOfCharacter,
            List<String> relatedFactKeys, List<RelationshipEventInput> relatedEvents
    ) {
    }

    public record RelationshipEventDocument(String eventKey, String interpretation) {
    }

    public record RelationshipEventInput(String eventKey, String interpretation) {
    }

    public record RuleDocument(
            UUID id, String key, String name, Map<String, Object> condition,
            boolean enabled, int evaluationOrder, List<ActionDocument> actions
    ) {
    }

    public record RuleInput(
            String key, String name, Map<String, Object> condition,
            boolean enabled, int evaluationOrder, List<ActionInput> actions
    ) {
    }

    public record ActionDocument(
            UUID id, int actionOrder, String actionType, String targetType,
            String targetKey, Map<String, Object> configuration
    ) {
    }

    public record ActionInput(
            int actionOrder, String actionType, String targetType,
            String targetKey, Map<String, Object> configuration
    ) {
    }
}
