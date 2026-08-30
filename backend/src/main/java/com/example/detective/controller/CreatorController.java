package com.example.detective.controller;

import static com.example.detective.dto.CreatorDtos.*;

import com.example.detective.service.CreatorService;
import com.example.detective.security.AuthenticatedUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/creator/stories")
public class CreatorController {
    private final CreatorService creatorService;

    public CreatorController(CreatorService creatorService) {
        this.creatorService = creatorService;
    }

    @GetMapping
    public List<StoryListItem> listStories(@AuthenticationPrincipal AuthenticatedUser user) {
        return creatorService.listStories(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StoryDocument createStory(
            @AuthenticationPrincipal AuthenticatedUser user, @RequestBody CreateStoryRequest request
    ) {
        return creatorService.createStory(user.id(), request);
    }

    @GetMapping("/{storyId}")
    public StoryDocument getStory(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID storyId
    ) {
        return creatorService.getStory(user.id(), storyId);
    }

    @PutMapping("/{storyId}")
    public StoryDocument saveStory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID storyId,
            @RequestBody SaveStoryDocument request
    ) {
        return creatorService.saveStory(user.id(), storyId, request);
    }

    @PostMapping("/{storyId}/drafts")
    public StoryDocument createDraft(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID storyId
    ) {
        return creatorService.createDraft(user.id(), storyId);
    }

    @PostMapping("/{storyId}/publish")
    public StoryDocument publish(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID storyId
    ) {
        return creatorService.publish(user.id(), storyId);
    }
}
