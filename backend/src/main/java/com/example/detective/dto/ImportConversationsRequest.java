package com.example.detective.dto;

import java.util.List;

public record ImportConversationsRequest(List<ConversationImport> conversations) {
    public record ConversationImport(String characterId, List<MessageImport> messages) {
    }

    public record MessageImport(String role, String content) {
    }
}
