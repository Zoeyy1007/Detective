package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.dto.CreateGameRequest;
import com.example.detective.dto.GameCommandRequest;
import com.example.detective.exception.InvalidGameCommandException;
import com.example.detective.game.GameEventRecorder;
import com.example.detective.game.RuleEngine;
import com.example.detective.model.GameSession;
import com.example.detective.model.ProcessedGameCommand;
import com.example.detective.model.Story;
import com.example.detective.model.StoryVersion;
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
import com.example.detective.repository.TimelineEventRepository;
import com.example.detective.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GameSessionIdempotencyTest {
    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final ProcessedGameCommandRepository commands = mock(ProcessedGameCommandRepository.class);
    private final StoryVersionRepository versions = mock(StoryVersionRepository.class);
    private final CharacterRepository characters = mock(CharacterRepository.class);
    private final EvidenceRepository evidence = mock(EvidenceRepository.class);
    private final FactRepository facts = mock(FactRepository.class);
    private final TimelineEventRepository timeline = mock(TimelineEventRepository.class);
    private final SessionEvidenceRepository sessionEvidence = mock(SessionEvidenceRepository.class);
    private final SessionFactRepository sessionFacts = mock(SessionFactRepository.class);
    private final SessionEventRepository sessionEvents = mock(SessionEventRepository.class);
    private final RuleEngine rules = mock(RuleEngine.class);
    private final GameEventRecorder events = mock(GameEventRecorder.class);
    private final UserRepository users = mock(UserRepository.class);
    private final GameSessionService service = new GameSessionService(
            sessions, commands, versions, characters, evidence, facts, timeline,
            sessionEvidence, sessionFacts, sessionEvents, rules, events, users
    );

    @Test
    void replaysGameCreationForTheSamePlayerRequestId() {
        UUID playerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        GameSession session = stateReadySession("story-one");
        when(users.findByIdForUpdate(playerId)).thenReturn(Optional.of(mock(UserAccount.class)));
        when(sessions.findByPlayer_IdAndClientRequestId(playerId, requestId)).thenReturn(Optional.of(session));

        var result = service.createGame(new CreateGameRequest("story-one", requestId), playerId);

        assertThat(result.storyId()).isEqualTo("story-one");
        verify(sessions, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void duplicateCommandDoesNotExecuteSideEffectsAgainAndRejectsPayloadReuse() {
        UUID gameId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID commandId = UUID.randomUUID();
        GameSession session = stateReadySession("story-one");
        ProcessedGameCommand processed = mock(ProcessedGameCommand.class);
        when(session.getId()).thenReturn(gameId);
        when(sessions.findByIdForUpdateAndPlayerId(gameId, playerId)).thenReturn(Optional.of(session));
        when(commands.findByGameSession_IdAndCommandId(gameId, commandId)).thenReturn(Optional.of(processed));
        when(processed.getAction()).thenReturn("OPEN_CHARACTER");
        when(processed.getCharacterId()).thenReturn("witness");

        service.applyCommand(
                gameId, new GameCommandRequest(commandId, "OPEN_CHARACTER", "witness"), playerId
        );

        verify(rules, never()).evaluate(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
        verify(events, never()).record(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()
        );
        assertThatThrownBy(() -> service.applyCommand(
                gameId, new GameCommandRequest(commandId, "UNLOCK_ARCHIVE", null), playerId
        )).isInstanceOf(InvalidGameCommandException.class)
                .hasMessageContaining("already used");
    }

    private GameSession stateReadySession(String storySlug) {
        GameSession session = mock(GameSession.class);
        StoryVersion version = mock(StoryVersion.class);
        Story story = mock(Story.class);
        UUID versionId = UUID.randomUUID();
        when(session.getStoryVersion()).thenReturn(version);
        when(session.getStatus()).thenReturn("ACTIVE");
        when(session.getStartedAt()).thenReturn(Instant.EPOCH);
        when(session.getUpdatedAt()).thenReturn(Instant.EPOCH);
        when(version.getId()).thenReturn(versionId);
        when(version.getVersionNumber()).thenReturn(1);
        when(version.getStory()).thenReturn(story);
        when(story.getSlug()).thenReturn(storySlug);
        when(evidence.countByStoryVersion_Id(versionId)).thenReturn(0L);
        when(sessionEvidence.findAllByGameSession_IdOrderByDiscoveredAtAsc(
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of());
        when(sessionFacts.findAllByGameSession_IdOrderByDiscoveredAtAsc(
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of());
        when(sessionEvents.findAllByGameSession_IdOrderByOccurredAtAsc(
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of());
        return session;
    }
}
