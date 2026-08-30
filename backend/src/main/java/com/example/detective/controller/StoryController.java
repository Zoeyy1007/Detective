package com.example.detective.controller;

import com.example.detective.dto.StoryDetailResponse;
import com.example.detective.dto.StorySummaryResponse;
import com.example.detective.service.StoryService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stories")
public class StoryController {
    private final StoryService storyService;

    public StoryController(StoryService storyService) {
        this.storyService = storyService;
    }

    @GetMapping
    public List<StorySummaryResponse> listStories() {
        return storyService.listPublishedStories();
    }

    @GetMapping("/{slug}")
    public StoryDetailResponse getStory(@PathVariable String slug) {
        return storyService.getPublishedStory(slug);
    }
}
