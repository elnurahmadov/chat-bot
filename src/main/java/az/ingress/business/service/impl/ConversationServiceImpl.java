package az.ingress.business.service.impl;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CreateConversationRequest;
import az.ingress.business.mapper.ConversationMapper;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatTurn;
import az.ingress.business.service.ConversationService;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationRepository;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.MessageRole;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.security.EmployeeContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conversations of the current employee. An employee can only see and change their own conversations;
 * someone else's conversation is reported as not found.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConversationServiceImpl implements ConversationService {

    private static final int TITLE_MAX_LENGTH = 80;

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationMapper conversationMapper;
    private final ChatbotProperties properties;

    @Transactional
    @Override
    public ConversationResponse create(EmployeeContext employee, CreateConversationRequest request) {
        Conversation conversation = newConversation(employee, request == null ? null : request.title());
        log.debug("Conversation {} created", conversation.getId());
        return conversationMapper.toResponse(conversation);
    }

    @Override
    public List<ConversationResponse> list(EmployeeContext employee) {
        return conversationMapper.toResponses(
                conversationRepository.findAllByEmployeeUsernameOrderByUpdatedAtDesc(employee.username()));
    }

    @Override
    public ConversationResponse get(EmployeeContext employee, UUID id) {
        return conversationMapper.toResponse(findOwn(employee, id));
    }

    @Override
    public List<ChatMessageResponse> getMessages(EmployeeContext employee, UUID id) {
        Conversation conversation = findOwn(employee, id);
        return conversationMapper.toMessageResponses(
                chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(conversation.getId()));
    }

    /** Soft delete: the conversation is hidden from the employee, the data stays in the database. */
    @Transactional
    @Override
    public void delete(EmployeeContext employee, UUID id) {
        Conversation conversation = findOwn(employee, id);
        conversation.markDeleted(employee.username());
        log.debug("Conversation {} soft-deleted", id);
    }

    /**
     * Opens a question turn: resolves (or creates) the conversation, loads its recent history and stores the
     * (already PII-masked) question. Short transaction — the LLM is called outside of it.
     */
    @Transactional
    @Override
    public ChatTurn startTurn(EmployeeContext employee, UUID conversationId, String maskedQuestion) {
        Conversation conversation = conversationId == null
                ? newConversation(employee, toTitle(maskedQuestion))
                : findOwn(employee, conversationId);

        List<ChatTurn.HistoryMessage> history = conversationId == null ? List.of() : loadHistory(conversation.getId());

        ChatMessage question = new ChatMessage();
        question.setConversation(conversation);
        question.setRole(MessageRole.USER);
        question.setContent(maskedQuestion);
        chatMessageRepository.save(question);

        return new ChatTurn(conversation.getId(), history);
    }

    /** Stores the assistant answer with its audit data and moves the conversation to the top of the list. */
    @Transactional
    @Override
    public ChatMessage saveAnswer(UUID conversationId, AnswerRecord answer) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));
        conversation.setUpdatedAt(Instant.now());

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(MessageRole.ASSISTANT);
        message.setContent(answer.content());
        message.setModelName(answer.modelName());
        message.setPromptTokens(answer.promptTokens());
        message.setCompletionTokens(answer.completionTokens());
        message.setLatencyMs(answer.latencyMs());
        message.setSources(new ArrayList<>(answer.sources()));
        return chatMessageRepository.saveAndFlush(message);
    }

    private List<ChatTurn.HistoryMessage> loadHistory(UUID conversationId) {
        int max = properties.chat().maxHistoryMessages();
        if (max == 0) {
            return List.of();
        }
        List<ChatTurn.HistoryMessage> history = new ArrayList<>(chatMessageRepository
                .findByConversationIdOrderByCreatedAtDesc(conversationId, Limit.of(max)).stream()
                .map(m -> new ChatTurn.HistoryMessage(m.getRole(), m.getContent()))
                .toList());
        Collections.reverse(history);
        return history;
    }

    private Conversation newConversation(EmployeeContext employee, String title) {
        Conversation conversation = new Conversation();
        conversation.setEmployeeUsername(employee.username());
        conversation.setTitle(title);
        // Flush so that the DB-generated timestamps are populated in the response
        return conversationRepository.saveAndFlush(conversation);
    }

    private Conversation findOwn(EmployeeContext employee, UUID id) {
        return conversationRepository.findByIdAndEmployeeUsername(id, employee.username())
                .orElseThrow(() -> new ConversationNotFoundException(id));
    }

    private static String toTitle(String question) {
        String singleLine = question.replaceAll("\\s+", " ").strip();
        return singleLine.length() <= TITLE_MAX_LENGTH ? singleLine : singleLine.substring(0, TITLE_MAX_LENGTH - 1) + "…";
    }
}
