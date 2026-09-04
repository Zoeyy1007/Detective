package com.example.detective.service;

import com.example.detective.model.Conversation;
import com.example.detective.model.ConversationSummary;
import com.example.detective.model.Message;
import com.example.detective.prompt.ConversationMemory;
import com.example.detective.prompt.DialogueResponseContract;
import com.example.detective.repository.ConversationSummaryRepository;
import com.example.detective.repository.MessageRepository;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ConversationMemoryService {
    private static final int STATEMENT_LIMIT = 24;
    private static final int LIST_LIMIT = 24;
    private static final int TEXT_LIMIT = 280;

    private final MessageRepository messageRepository;
    private final ConversationSummaryRepository summaryRepository;
    private final int compactionThreshold;
    private final int messagesToKeep;

    public ConversationMemoryService(
            MessageRepository messageRepository,
            ConversationSummaryRepository summaryRepository,
            @Value("${app.llm.compaction-threshold:16}") int compactionThreshold,
            @Value("${app.llm.messages-to-keep:8}") int messagesToKeep
    ) {
        this.messageRepository = messageRepository;
        this.summaryRepository = summaryRepository;
        this.compactionThreshold = compactionThreshold;
        this.messagesToKeep = messagesToKeep;
    }

    public boolean compactIfNeeded(Conversation conversation) {
        List<Message> all = messageRepository.findAllByConversation_IdOrderByCreatedAtAsc(conversation.getId());
        if (all.size() < compactionThreshold) return false;
        ConversationSummary previousSummary = summaryRepository
                .findFirstByConversation_IdOrderByCreatedAtDesc(conversation.getId())
                .orElse(null);
        UUID covered = previousSummary == null || previousSummary.getCoveredThroughMessage() == null
                ? null
                : previousSummary.getCoveredThroughMessage().getId();
        int coveredIndex = indexOf(all, covered);
        int throughIndex = all.size() - messagesToKeep - 1;
        if (throughIndex <= coveredIndex) return false;
        int compactionBatchSize = Math.max(1, compactionThreshold - messagesToKeep);
        if (throughIndex - coveredIndex < compactionBatchSize) return false;

        ConversationMemory previous = previousSummary == null
                ? ConversationMemory.empty()
                : ConversationMemory.fromMap(previousSummary.getSummary());
        ConversationMemory memory = merge(previous, all.subList(coveredIndex + 1, throughIndex + 1));
        Map<String, Object> serialized = memory.toMap();
        summaryRepository.save(new ConversationSummary(
                conversation,
                all.get(throughIndex),
                serialized,
                Math.max(1, serialized.toString().length() / 4)
        ));
        return true;
    }

    private int indexOf(List<Message> messages, UUID messageId) {
        if (messageId == null) return -1;
        for (int index = 0; index < messages.size(); index++) {
            if (messageId.equals(messages.get(index).getId())) return index;
        }
        return -1;
    }

    private ConversationMemory merge(ConversationMemory previous, List<Message> messages) {
        List<ConversationMemory.SourcedStatement> playerMessages = new ArrayList<>(previous.playerMessages());
        List<ConversationMemory.SourcedStatement> speakerStatements = new ArrayList<>(previous.speakerStatements());
        List<String> openQuestions = new ArrayList<>(previous.openQuestions());
        List<String> discussedTopics = new ArrayList<>(previous.discussedTopics());
        for (Message message : messages) {
            if ("PLAYER".equals(message.getRole())) {
                playerMessages.add(statement(message.getContent(), message));
                continue;
            }
            if (!"CHARACTER".equals(message.getRole())) continue;
            DialogueResponseContract.MemoryDelta delta = DialogueResponseContract
                    .parse(message.getStructuredResponse(), message.getContent()).memoryDelta();
            List<String> statements = delta.speakerStatements().isEmpty()
                    ? List.of(message.getContent())
                    : delta.speakerStatements();
            statements.forEach(value -> speakerStatements.add(statement(value, message)));
            openQuestions.addAll(delta.openQuestions());
            discussedTopics.addAll(delta.discussedTopics());
        }
        return new ConversationMemory(
                ConversationMemory.CURRENT_SCHEMA_VERSION,
                tailDistinctStatements(playerMessages, STATEMENT_LIMIT),
                tailDistinctStatements(speakerStatements, STATEMENT_LIMIT),
                tailDistinctStrings(openQuestions, LIST_LIMIT),
                tailDistinctStrings(discussedTopics, LIST_LIMIT),
                previous.legacyDigest()
        );
    }

    private ConversationMemory.SourcedStatement statement(String value, Message source) {
        String text = value == null ? "" : value.trim();
        if (text.length() > TEXT_LIMIT) text = text.substring(0, TEXT_LIMIT);
        return new ConversationMemory.SourcedStatement(text, source.getId().toString());
    }

    private List<ConversationMemory.SourcedStatement> tailDistinctStatements(
            List<ConversationMemory.SourcedStatement> values, int limit
    ) {
        LinkedHashSet<ConversationMemory.SourcedStatement> distinct = new LinkedHashSet<>(values);
        List<ConversationMemory.SourcedStatement> result = new ArrayList<>(distinct);
        return List.copyOf(result.subList(Math.max(0, result.size() - limit), result.size()));
    }

    private List<String> tailDistinctStrings(List<String> values, int limit) {
        LinkedHashSet<String> distinct = new LinkedHashSet<>();
        values.stream().map(String::trim).filter(value -> !value.isBlank()).forEach(distinct::add);
        List<String> result = new ArrayList<>(distinct);
        return List.copyOf(result.subList(Math.max(0, result.size() - limit), result.size()));
    }
}
