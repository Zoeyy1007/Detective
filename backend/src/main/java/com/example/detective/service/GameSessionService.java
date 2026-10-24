package com.example.detective.service;

import com.example.detective.dto.CreateGameRequest;
import com.example.detective.dto.DiscoveredEvidenceResponse;
import com.example.detective.dto.GameCommandRequest;
import com.example.detective.dto.GameEventResponse;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.exception.ResourceNotFoundException;
import com.example.detective.game.GameEvent;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.RuleEngine;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.Evidence;
import com.example.detective.model.GameSession;
import com.example.detective.model.ProcessedGameCommand;
import com.example.detective.model.SessionEvidence;
import com.example.detective.model.SessionFact;
import com.example.detective.model.StoryVersion;
import com.example.detective.model.StoryEvent;
import com.example.detective.model.UserAccount;
import com.example.detective.repository.CharacterRepository;
import com.example.detective.repository.EvidenceRepository;
import com.example.detective.repository.FactRepository;
import com.example.detective.repository.GameSessionRepository;
import com.example.detective.repository.ProcessedGameCommandRepository;
import com.example.detective.repository.SessionEventRepository;
import com.example.detective.repository.SessionEvidenceRepository;
import com.example.detective.repository.SessionFactRepository;
import com.example.detective.repository.StoryVersionRepository;
import com.example.detective.repository.StoryEventRepository;
import com.example.detective.repository.UserRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GameSessionService {
    private final GameSessionRepository gameSessionRepository;
    private final ProcessedGameCommandRepository processedCommandRepository;
    private final StoryVersionRepository storyVersionRepository;
    private final CharacterRepository characterRepository;
    private final EvidenceRepository evidenceRepository;
    private final FactRepository factRepository;
    private final StoryEventRepository timelineEventRepository;
    private final SessionEvidenceRepository sessionEvidenceRepository;
    private final SessionFactRepository sessionFactRepository;
    private final SessionEventRepository sessionEventRepository;
    private final RuleEngine ruleEngine;
    private final GameEventRecorder eventRecorder;
    private final UserRepository userRepository;

    public GameSessionService(
            GameSessionRepository gameSessionRepository,
            ProcessedGameCommandRepository processedCommandRepository,
            StoryVersionRepository storyVersionRepository,
            CharacterRepository characterRepository,
            EvidenceRepository evidenceRepository,
            FactRepository factRepository,
            StoryEventRepository timelineEventRepository,
            SessionEvidenceRepository sessionEvidenceRepository,
            SessionFactRepository sessionFactRepository,
            SessionEventRepository sessionEventRepository,
            RuleEngine ruleEngine,
            GameEventRecorder eventRecorder,
            UserRepository userRepository
    ) {
        this.gameSessionRepository = gameSessionRepository;
        this.processedCommandRepository = processedCommandRepository;
        this.storyVersionRepository = storyVersionRepository;
        this.characterRepository = characterRepository;
        this.evidenceRepository = evidenceRepository;
        this.factRepository = factRepository;
        this.timelineEventRepository = timelineEventRepository;
        this.sessionEvidenceRepository = sessionEvidenceRepository;
        this.sessionFactRepository = sessionFactRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.ruleEngine = ruleEngine;
        this.eventRecorder = eventRecorder;
        this.userRepository = userRepository;
    }

    @Transactional
    public GameStateResponse createGame(CreateGameRequest request, UUID playerId) {
        UserAccount player = userRepository.findByIdForUpdate(playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Player account not found: " + playerId));
        GameSession replay = gameSessionRepository
                .findByPlayer_IdAndClientRequestId(playerId, request.clientRequestId())
                .orElse(null);
        if (replay != null) {
            if (!replay.getStoryVersion().getStory().getSlug().equals(request.storyId())) {
                throw new InvalidGameCommandException(
                        "The client request id was already used to create a different story."
                );
            }
            return toState(replay, List.of());
        }
        StoryVersion version = storyVersionRepository
                .findFirstByStory_SlugAndStatusOrderByVersionNumberDesc(request.storyId(), "PUBLISHED")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No published story exists for story id: " + request.storyId()
                ));
        GameSession session = gameSessionRepository.save(new GameSession(version, player, request.clientRequestId()));
        Instant now = Instant.now();
        List<SessionEvidence> initialEvidence = evidenceRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId())
                .stream()
                .filter(Evidence::isInitialVisible)
                .map(evidence -> new SessionEvidence(session, evidence, "INITIAL", "story-start", now))
                .toList();
        sessionEvidenceRepository.saveAll(initialEvidence);
        List<SessionFact> publicFacts = factRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(version.getId())
                .stream()
                .filter(fact -> !fact.isHidden())
                .map(fact -> new SessionFact(session, fact, "INITIAL", "public-knowledge", now))
                .toList();
        sessionFactRepository.saveAll(publicFacts);
        List<StoryEvent> publicEvents = timelineEventRepository.findAllByStoryVersion_Id(version.getId()).stream()
                .filter(StoryEvent::isPubliclyKnown)
                .toList();
        publicEvents.forEach(event -> eventRecorder.record(
                session, event.getKey(), Map.of("eventId", event.getKey(), "source", "public-knowledge"), now
        ));
        eventRecorder.record(session, "SESSION_STARTED", Map.of(
                "storyId", version.getStory().getSlug(),
                "storyVersion", version.getVersionNumber(),
                "initialEvidenceCount", initialEvidence.size(),
                "publicFactCount", publicFacts.size(),
                "publicEventCount", publicEvents.size()
        ), now);
        return toState(session, List.of());
    }

    @Transactional(readOnly = true)
    public List<GameStateResponse> listGames(UUID playerId) {
        return gameSessionRepository.findAllByPlayer_IdOrderByUpdatedAtDesc(playerId).stream()
                .map(session -> toState(session, List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public GameStateResponse getGame(UUID gameId, UUID playerId) {
        return toState(findSession(gameId, playerId), List.of());
    }

    @Transactional
    public GameStateResponse applyCommand(UUID gameId, GameCommandRequest request, UUID playerId) {
        GameSession session = gameSessionRepository.findByIdForUpdateAndPlayerId(gameId, playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Game session not found: " + gameId));
        String action = request.action().trim().toUpperCase(Locale.ROOT);
        String characterId = normalize(request.characterId());
        ProcessedGameCommand existing = processedCommandRepository
                .findByGameSession_IdAndCommandId(gameId, request.commandId())
                .orElse(null);
        if (existing != null) {
            if (!existing.getAction().equals(action)
                    || !Objects.equals(existing.getCharacterId(), characterId)) {
                throw new InvalidGameCommandException(
                        "The command id was already used for a different game command."
                );
            }
            return toState(session, List.of());
        }
        if (session.isAbandoned() && !"ABANDON_GAME".equals(action)) {
            throw new InvalidGameCommandException("An abandoned game session cannot accept new commands.");
        }
        Instant now = Instant.now();
        List<String> newlyUnlocked = switch (action) {
            case "OPEN_CHARACTER" -> openCharacter(session, characterId, now);
            case "ABANDON_GAME" -> {
                abandonGame(session, now);
                yield List.of();
            }
            case "UNLOCK_ARCHIVE" -> unlockArchive(session, now);
            default -> throw new InvalidGameCommandException("Unsupported game action: " + request.action());
        };
        processedCommandRepository.save(new ProcessedGameCommand(
                session, request.commandId(), action, characterId
        ));
        return toState(session, newlyUnlocked);
    }

    @Transactional(readOnly = true)
    public List<DiscoveredEvidenceResponse> getDiscoveredEvidence(UUID gameId, UUID playerId) {
        findSession(gameId, playerId);
        return sessionEvidenceRepository.findAllByGameSession_IdOrderByDiscoveredAtAsc(gameId).stream()
                .sorted(Comparator.comparingInt(item -> item.getEvidence().getSortOrder()))
                .map(item -> new DiscoveredEvidenceResponse(
                        item.getEvidence().getId(),
                        item.getEvidence().getKey(),
                        item.getEvidence().getTitle(),
                        item.getEvidence().getDescription(),
                        item.getEvidence().getType(),
                        item.getEvidence().getContentMarkdown(),
                        item.getEvidence().getFileUrl(),
                        item.getSourceType(),
                        item.getSourceKey(),
                        item.getDiscoveredAt(),
                        item.getEvidence().getCategory()
                ))
                .toList();
    }

    private List<String> openCharacter(GameSession session, String characterId, Instant now) {
        DetectiveCharacter character = requireCharacter(session, characterId);
        eventRecorder.record(session, "CHARACTER_OPENED", Map.of(
                "characterId", character.getKey()
        ), now);
        RuleEngine.RuleEvaluation evaluation = ruleEngine.evaluate(
                session, GameEvent.command("OPEN_CHARACTER", character.getKey(), null), now
        );
        if (!evaluation.ruleKeys().isEmpty()) session.advanceContextRevision();
        return evaluation.evidenceKeys();
    }

    private void abandonGame(GameSession session, Instant now) {
        if (session.abandon(now)) {
            session.advanceContextRevision();
            eventRecorder.record(session, "SESSION_ABANDONED", Map.of(), now);
        }
    }

    private List<String> unlockArchive(GameSession session, Instant now) {
        List<Evidence> allEvidence = evidenceRepository
                .findAllByStoryVersion_IdOrderBySortOrderAsc(session.getStoryVersion().getId());
        int threshold = unlockThreshold(allEvidence.size());
        long discovered = sessionEvidenceRepository.countByGameSession_Id(session.getId());
        if (!session.isSolved() && discovered < threshold) {
            eventRecorder.record(session, "ARCHIVE_UNLOCK_REJECTED", Map.of(
                    "discoveredEvidence", discovered,
                    "requiredEvidence", threshold
            ), now);
            return List.of();
        }
        if (session.isArchiveUnlocked()) {
            return List.of();
        }
        session.unlockArchive();
        List<String> newlyUnlocked = new ArrayList<>();
        for (Evidence evidence : allEvidence) {
            if (unlockEvidence(session, evidence, "ARCHIVE", "player-request", now)) {
                newlyUnlocked.add(evidence.getKey());
            }
        }
        eventRecorder.record(session, "ARCHIVE_UNLOCKED", Map.of(
                "releasedEvidenceCount", newlyUnlocked.size()
        ), now);
        session.advanceContextRevision();
        return List.copyOf(newlyUnlocked);
    }

    private boolean unlockEvidence(
            GameSession session,
            Evidence evidence,
            String sourceType,
            String sourceKey,
            Instant discoveredAt
    ) {
        if (sessionEvidenceRepository.existsByGameSession_IdAndEvidence_Id(session.getId(), evidence.getId())) {
            return false;
        }
        sessionEvidenceRepository.save(new SessionEvidence(
                session,
                evidence,
                sourceType,
                sourceKey,
                discoveredAt
        ));
        return true;
    }

    private DetectiveCharacter requireCharacter(GameSession session, String characterId) {
        String key = requireText(characterId, "A character id is required for this action.");
        DetectiveCharacter character = characterRepository
                .findByStoryVersion_IdAndKey(session.getStoryVersion().getId(), key)
                .orElseThrow(() -> new InvalidGameCommandException(
                        "Character does not belong to this game: " + key
                ));
        if (!character.isDialogueAvailable()) {
            throw new InvalidGameCommandException("Character is unavailable for dialogue: " + key);
        }
        return character;
    }

    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new InvalidGameCommandException(message);
        }
        return value.trim();
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private GameSession findSession(UUID gameId, UUID playerId) {
        return gameSessionRepository.findByIdAndPlayer_Id(gameId, playerId)
                .orElseThrow(() -> new ResourceNotFoundException("Game session not found: " + gameId));
    }

    private GameStateResponse toState(GameSession session, List<String> newlyUnlocked) {
        UUID gameId = session.getId();
        List<String> evidence = sessionEvidenceRepository
                .findAllByGameSession_IdOrderByDiscoveredAtAsc(gameId)
                .stream()
                .sorted(Comparator.comparingInt(item -> item.getEvidence().getSortOrder()))
                .map(item -> item.getEvidence().getKey())
                .toList();
        List<String> facts = sessionFactRepository
                .findAllByGameSession_IdOrderByDiscoveredAtAsc(gameId)
                .stream()
                .map(item -> item.getFact().getKey())
                .toList();
        List<GameEventResponse> events = sessionEventRepository
                .findAllByGameSession_IdOrderByOccurredAtAsc(gameId)
                .stream()
                .map(event -> new GameEventResponse(
                        event.getId(),
                        event.getKey(),
                        event.getType(),
                        event.getPayload(),
                        event.getOccurredAt()
                ))
                .toList();
        StoryVersion version = session.getStoryVersion();
        int totalEvidence = Math.toIntExact(evidenceRepository.countByStoryVersion_Id(version.getId()));
        return new GameStateResponse(
                gameId,
                version.getStory().getSlug(),
                version.getId(),
                version.getVersionNumber(),
                session.getStatus(),
                session.isSolved(),
                session.isArchiveUnlocked(),
                unlockThreshold(totalEvidence),
                totalEvidence,
                evidence,
                facts,
                events,
                List.copyOf(newlyUnlocked),
                session.getStartedAt(),
                session.getCompletedAt(),
                session.getUpdatedAt()
        );
    }

    private int unlockThreshold(int evidenceCount) {
        return (int) Math.ceil(evidenceCount * 0.6d);
    }
}
