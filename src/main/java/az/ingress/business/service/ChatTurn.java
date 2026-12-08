package az.ingress.business.service;

import az.ingress.core.entity.ConversationStatus;
import az.ingress.core.entity.MessageRole;

import java.util.List;
import java.util.UUID;

/**
 * Start of a question turn: the conversation, the stored question, the conversation's status after the question was
 * stored and its previous AI-phase messages (oldest first), loaded before the new question was stored.
 */
public record ChatTurn(UUID conversationId, UUID questionId, ConversationStatus status, List<HistoryMessage> history) {

    /**
     * The conversation was handed off: an operator answers, the AI is not called.
     */
    public boolean answeredByOperator() {
        return status != ConversationStatus.AI_ACTIVE;
    }

    public record HistoryMessage(MessageRole role, String content) {
    }
}
