package az.ingress.business.service;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.core.security.EmployeeContext;

/**
 * Answers employees' questions from the bank's documents (RAG).
 */
public interface ChatService {

    /**
     * One question → one grounded answer with sources. Starts a new conversation when
     * {@code request.conversationId()} is null.
     */
    ChatAnswerResponse ask(EmployeeContext employee, ChatQuestionRequest request);
}
