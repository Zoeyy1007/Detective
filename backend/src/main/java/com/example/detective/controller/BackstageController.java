package com.example.detective.controller;

import com.example.detective.dto.BackstageDtos.CreatorAccessRequest;
import com.example.detective.dto.BackstageDtos.MetricsResponse;
import com.example.detective.dto.BackstageDtos.UserSummary;
import com.example.detective.security.AuthenticatedUser;
import com.example.detective.service.BackstageService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/backstage")
public class BackstageController {
    private final BackstageService backstage;

    public BackstageController(BackstageService backstage) {
        this.backstage = backstage;
    }

    @GetMapping("/users")
    public List<UserSummary> users(@RequestParam(defaultValue = "") String query) {
        return backstage.users(query);
    }

    @PatchMapping("/users/{userId}/creator-access")
    public UserSummary setCreatorAccess(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID userId,
            @Valid @RequestBody CreatorAccessRequest request
    ) {
        return backstage.setCreatorAccess(actor.id(), userId, request.activated());
    }

    @GetMapping("/metrics")
    public MetricsResponse metrics() {
        return backstage.metrics();
    }
}
