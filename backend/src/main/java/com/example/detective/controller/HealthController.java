package com.example.detective.controller;

import com.example.detective.dto.HealthResponse;
import com.example.detective.repository.StoryRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {
    private final JdbcTemplate jdbcTemplate;
    private final StoryRepository storyRepository;

    public HealthController(JdbcTemplate jdbcTemplate, StoryRepository storyRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.storyRepository = storyRepository;
    }

    @GetMapping
    public HealthResponse health() {
        String database = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        return new HealthResponse("ok", database, storyRepository.count());
    }
}
