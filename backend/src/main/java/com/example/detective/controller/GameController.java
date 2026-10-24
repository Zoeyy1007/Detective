package com.example.detective.controller;

import com.example.detective.dto.CreateGameRequest;
import com.example.detective.dto.DiscoveredEvidenceResponse;
import com.example.detective.dto.GameCommandRequest;
import com.example.detective.dto.GameStateResponse;
import com.example.detective.dto.StoryDetailResponse;
import com.example.detective.service.GameSessionService;
import com.example.detective.service.StoryService;
import com.example.detective.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/games")
public class GameController {
    private final GameSessionService gameSessionService;
    private final StoryService storyService;

    public GameController(GameSessionService gameSessionService, StoryService storyService) {
        this.gameSessionService = gameSessionService;
        this.storyService = storyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GameStateResponse createGame(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateGameRequest request
    ) {
        return gameSessionService.createGame(request, user.id());
    }

    @GetMapping
    public List<GameStateResponse> listGames(@AuthenticationPrincipal AuthenticatedUser user) {
        return gameSessionService.listGames(user.id());
    }

    @GetMapping("/{gameId}")
    public GameStateResponse getGame(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID gameId
    ) {
        return gameSessionService.getGame(gameId, user.id());
    }

    @GetMapping("/{gameId}/story")
    public StoryDetailResponse getGameStory(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID gameId
    ) {
        return storyService.getGameStory(gameId, user.id());
    }

    @PostMapping("/{gameId}/commands")
    public GameStateResponse applyCommand(
            @PathVariable UUID gameId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody GameCommandRequest request
    ) {
        return gameSessionService.applyCommand(gameId, request, user.id());
    }

    @GetMapping("/{gameId}/evidence")
    public List<DiscoveredEvidenceResponse> getDiscoveredEvidence(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID gameId
    ) {
        return gameSessionService.getDiscoveredEvidence(gameId, user.id());
    }
}
