package az.ingress.business.service;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.core.security.CustomerContext;

/**
 * Answers customers' questions from the bank's documents (RAG) or forwards them to the operators.
 */
public interface ChatService {

    /**
     * One question in the customer's open conversation:
     * <ul>
     *   <li>conversation with the AI, relevant documents found → grounded answer; if the documents do not contain the
     *   answer, the conversation is handed off to the operators;</li>
     *   <li>no documents found → the question is classified: not about the bank → fixed refusal, greeting / thanks →
     *   fixed polite reply, about the bank → handed off to the operators;</li>
     *   <li>conversation already handed off → the question is only stored for the operator, the AI is not called.</li>
     * </ul>
     * A closed conversation → 409.
     */
    ChatAnswerResponse ask(CustomerContext customer, ChatQuestionRequest request);
}
