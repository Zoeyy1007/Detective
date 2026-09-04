package com.example.detective.controller;

import com.example.detective.dto.ChatMessageRequest;
import com.example.detective.dto.ChatResponse;
import com.example.detective.dto.ConversationResponse;
import com.example.detective.dto.DialogueTurnStatusResponse;
import com.example.detective.dto.ImportConversationsRequest;
import com.example.detective.service.ChatService;
import com.example.detective.security.AuthenticatedUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/games/{gameId}")
public class ChatController {
    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/characters/{characterId}/messages")
    public ChatResponse sendMessage(
            @PathVariable UUID gameId,
            @PathVariable String characterId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChatMessageRequest request
    ) {
        return chatService.send(
                gameId, characterId, request.message(), request.presentedEvidenceKey(), request.clientTurnId(), user.id()
        );
    }

    @GetMapping("/characters/{characterId}/messages")
    public ConversationResponse getConversation(
            @PathVariable UUID gameId,
            @PathVariable String characterId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return chatService.getConversation(gameId, characterId, user.id());
    }

    @GetMapping("/turns/{clientTurnId}")
    public DialogueTurnStatusResponse getTurnStatus(
            @PathVariable UUID gameId,
            @PathVariable UUID clientTurnId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return chatService.getTurnStatus(gameId, clientTurnId, user.id());
    }

    @GetMapping("/conversations")
    public List<ConversationResponse> listConversations(
            @PathVariable UUID gameId, @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return chatService.listConversations(gameId, user.id());
    }

    @PostMapping("/conversations/import")
    public List<ConversationResponse> importConversations(
            @PathVariable UUID gameId,
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody ImportConversationsRequest request
    ) {
        return chatService.importConversations(gameId, request, user.id());
    }
}
