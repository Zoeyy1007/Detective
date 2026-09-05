package com.example.detective.service;

import com.example.detective.config.LlmProperties;
import com.example.detective.model.Conversation;
import com.example.detective.model.DetectiveCharacter;
import com.example.detective.model.GameSession;
import com.example.detective.model.Message;
import com.example.detective.prompt.AuthorizedPromptContext;
import com.example.detective.prompt.DialogueMode;
import com.example.detective.repository.ConversationRepository;
import com.example.detective.repository.MessageRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Finds relevant messages from this game's witness conversations for the Case Assistant.
 * An interview is a conversation with a non-assistant character: character messages are testimony,
 * while player messages are retained as unverified player claims.
 */
@Service
public class InterviewRetrievalService {
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final int resultLimit;

    public InterviewRetrievalService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            LlmProperties properties
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.resultLimit = Math.max(1, properties.getInterviewResultLimit());
    }

    public List<AuthorizedPromptContext.InterviewExcerpt> retrieve(
            GameSession session, Conversation activeConversation, String query
    ) {
        Set<String> terms = RetrievalQuery.terms(query);
        boolean broad = RetrievalQuery.broad(query);
        List<ScoredExcerpt> candidates = new ArrayList<>();
        for (Conversation conversation : conversationRepository
                .findAllByGameSession_IdOrderByStartedAtAsc(session.getId())) {
            if (conversation.getId().equals(activeConversation.getId())) continue;
            DetectiveCharacter character = conversation.getCharacter();
            if (DialogueMode.forCharacter(character) == DialogueMode.CASE_ASSISTANT) continue;
            for (Message message : messageRepository
                    .findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId())) {
                if ("SYSTEM".equals(message.getRole())) continue;
                int score = scoreExcerpt(character, message, terms);
                if (!broad && score == 0) continue;
                candidates.add(new ScoredExcerpt(
                        new AuthorizedPromptContext.InterviewExcerpt(
                                character.getKey(), character.getName(), message.getId(),
                                "PLAYER".equals(message.getRole()) ? "PLAYER_CLAIM" : "WITNESS_TESTIMONY",
                                message.getContent()
                        ),
                        score,
                        message.getCreatedAt()
                ));
            }
        }
        return candidates.stream()
                .sorted(Comparator.comparingInt(ScoredExcerpt::score).reversed()
                        .thenComparing(ScoredExcerpt::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(resultLimit)
                .map(ScoredExcerpt::excerpt)
                .toList();
    }

    /**
     * A lexical relevance score used only to rank excerpts. It is not a truth or confidence score.
     * Each distinct query term adds 10 when it matches the witness identity and 2 when it appears
     * in the message text. Broad queries may include zero-score excerpts, ordered newest first.
     */
    private int scoreExcerpt(DetectiveCharacter character, Message message, Set<String> terms) {
        String identity = RetrievalQuery.normalize(character.getKey() + " " + character.getName());
        String content = RetrievalQuery.normalize(message.getContent());
        return terms.stream()
                .mapToInt(term -> (identity.contains(term) ? 10 : 0) + (content.contains(term) ? 2 : 0))
                .sum();
    }

    private record ScoredExcerpt(
            AuthorizedPromptContext.InterviewExcerpt excerpt,
            int score,
            Instant createdAt
    ) {
    }
}
