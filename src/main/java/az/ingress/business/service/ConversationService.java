package az.ingress.business.service;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CreateConversationRequest;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.security.EmployeeContext;

import java.util.List;
import java.util.UUID;

/**
 * Conversations of the current employee. An employee can only see and change their own conversations;
 * someone else's conversation is reported as not found.
 */
public interface ConversationService {

    ConversationResponse create(EmployeeContext employee, CreateConversationRequest request);

    /**
     * Own conversations, most recently updated first.
     */
    List<ConversationResponse> list(EmployeeContext employee);

    ConversationResponse get(EmployeeContext employee, UUID id);

    /**
     * Messages of an own conversation, oldest first.
     */
    List<ChatMessageResponse> getMessages(EmployeeContext employee, UUID id);

    /**
     * Soft delete: the conversation is hidden from the employee, the data stays in the database.
     */
    void delete(EmployeeContext employee, UUID id);

    /**
     * Used by the chat flow: resolves (or creates) the conversation, loads its recent history and stores the
     * already PII-masked question.
     */
    ChatTurn startTurn(EmployeeContext employee, UUID conversationId, String maskedQuestion);

    /**
     * Used by the chat flow: stores the assistant answer with its audit data.
     */
    ChatMessage saveAnswer(UUID conversationId, AnswerRecord answer);
}
