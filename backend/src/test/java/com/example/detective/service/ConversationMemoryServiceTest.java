package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.Message;
import com.example.detective.prompt.ConversationMemory;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.MessageRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ConversationMemoryServiceTest {
    private final MessageRepository messages = mock(MessageRepository.class);
    private final ConversationSummaryRepository summaries = mock(ConversationSummaryRepository.class);
    private final ConversationMemoryService service = new ConversationMemoryService(messages, summaries, properties());

    private static LlmProperties properties() {
        LlmProperties properties = new LlmProperties();
        properties.setCompactionThreshold(4);
        properties.setMessagesToKeep(2);
        return properties;
    }

    @Test
    void compactsCoveredTurnsIntoSourceAwareMemoryAndKeepsPlayerTextUnverified() {
        Conversation conversation = mock(Conversation.class);
        UUID conversationId = UUID.randomUUID();
        when(conversation.getId()).thenReturn(conversationId);
        Message player = message("PLAYER", "Alice had the key.", Map.of());
        Message character = message("CHARACTER", "I never had that key.", Map.of(
                "reply", "I never had that key.",
                "facts", List.of(),
                "referencedSourceIds", List.of(),
                "intent", "DENY",
                "memoryDelta", Map.of(
                        "speakerStatements", List.of("Denied having the key."),
                        "openQuestions", List.of("Who had the key?"),
                        "discussedTopics", List.of("key")
                )
        ));
        Message recentPlayer = message("PLAYER", "Then who did?", Map.of());
        Message recentCharacter = message("CHARACTER", "I do not know.", Map.of());
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(conversationId))
                .thenReturn(List.of(player, character, recentPlayer, recentCharacter));
        when(summaries.findFirstByConversation_IdOrderByCreatedAtDesc(conversationId))
                .thenReturn(Optional.empty());

        assertThat(service.compactIfNeeded(conversation)).isTrue();

        ArgumentCaptor<ConversationSummary> captor = ArgumentCaptor.forClass(ConversationSummary.class);
        org.mockito.Mockito.verify(summaries).save(captor.capture());
        ConversationMemory memory = ConversationMemory.fromMap(captor.getValue().getSummary());
        assertThat(memory.playerMessages()).singleElement().satisfies(item -> {
            assertThat(item.text()).isEqualTo("Alice had the key.");
            assertThat(item.sourceMessageId()).isEqualTo(player.getId().toString());
        });
        assertThat(memory.speakerStatements()).singleElement().satisfies(item ->
                assertThat(item.text()).isEqualTo("Denied having the key."));
        assertThat(memory.openQuestions()).containsExactly("Who had the key?");
        assertThat(captor.getValue().getCoveredThroughMessage()).isSameAs(character);
    }

    private Message message(String role, String content, Map<String, Object> structured) {
        Message message = mock(Message.class);
        when(message.getId()).thenReturn(UUID.randomUUID());
        when(message.getRole()).thenReturn(role);
        when(message.getContent()).thenReturn(content);
        when(message.getStructuredResponse()).thenReturn(structured);
        return message;
    }
}
