package com.example.detective.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.prompt.AuthorizedPromptContext;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.MessageRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InterviewRetrievalServiceTest {
    private final ConversationRepository conversations = mock(ConversationRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final InterviewRetrievalService service = new InterviewRetrievalService(
            conversations, messages, new LlmProperties()
    );

    @Test
    void returnsRelevantWitnessTestimonyAndPlayerClaimsWithProvenance() {
        GameSession session = mock(GameSession.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        Conversation active = conversation("case-assistant", "OTHER");
        Conversation witness = conversation("alice", "WITNESS");
        Message testimony = message("CHARACTER", "I was checking the alibi log.");
        Message claim = message("PLAYER", "Bob's alibi is false.");
        when(conversations.findAllByGameSession_IdOrderByStartedAtAsc(sessionId))
                .thenReturn(List.of(active, witness));
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(witness.getId()))
                .thenReturn(List.of(testimony, claim));

        List<AuthorizedPromptContext.InterviewExcerpt> result = service.retrieve(
                session, active, "compare the alibi"
        );

        assertThat(result).extracting(AuthorizedPromptContext.InterviewExcerpt::sourceType)
                .containsExactlyInAnyOrder("WITNESS_TESTIMONY", "PLAYER_CLAIM");
        assertThat(result).allSatisfy(item -> {
            assertThat(item.characterKey()).isEqualTo("alice");
            assertThat(item.messageId()).isNotNull();
        });
        verify(messages, never()).findAllByConversation_IdOrderByCreatedAtAsc(active.getId());
    }

    @Test
    void keepsRetrievedMessagesWholeForThePromptBudgeter() {
        GameSession session = mock(GameSession.class);
        UUID sessionId = UUID.randomUUID();
        when(session.getId()).thenReturn(sessionId);
        Conversation active = conversation("case-assistant", "OTHER");
        Conversation witness = conversation("alice", "WITNESS");
        Message testimony = message("CHARACTER", "terminal " + "x".repeat(3_000));
        when(conversations.findAllByGameSession_IdOrderByStartedAtAsc(sessionId))
                .thenReturn(List.of(active, witness));
        when(messages.findAllByConversation_IdOrderByCreatedAtAsc(witness.getId()))
                .thenReturn(List.of(testimony));

        AuthorizedPromptContext.InterviewExcerpt excerpt = service.retrieve(
                session, active, "terminal"
        ).getFirst();

        assertThat(excerpt.content()).isEqualTo("terminal " + "x".repeat(3_000));
    }

    private Conversation conversation(String key, String type) {
        Conversation conversation = mock(Conversation.class);
        DetectiveCharacter character = mock(DetectiveCharacter.class);
        when(conversation.getId()).thenReturn(UUID.randomUUID());
        when(conversation.getCharacter()).thenReturn(character);
        when(character.getKey()).thenReturn(key);
        when(character.getName()).thenReturn(key);
        when(character.getType()).thenReturn(type);
        return conversation;
    }

    private Message message(String role, String content) {
        Message message = mock(Message.class);
        when(message.getId()).thenReturn(UUID.randomUUID());
        when(message.getRole()).thenReturn(role);
        when(message.getContent()).thenReturn(content);
        return message;
    }
}
