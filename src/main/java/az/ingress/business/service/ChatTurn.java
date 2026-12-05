package az.ingress.business.service;

import az.ingress.core.entity.MessageRole;

import java.util.List;
import java.util.UUID;

/**
 * Start of a question/answer turn: the conversation and its previous messages (oldest first),
 * loaded before the new question was stored.
 */
public record ChatTurn(UUID conversationId, List<HistoryMessage> history) {

    public record HistoryMessage(MessageRole role, String content) {
    }
}
