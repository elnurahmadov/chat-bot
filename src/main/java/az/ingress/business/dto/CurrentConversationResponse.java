package az.ingress.business.dto;

import java.util.List;

/**
 * The customer's current conversation with its messages, oldest first.
 */
public record CurrentConversationResponse(
    ConversationResponse conversation,
    List<ChatMessageResponse> messages) {
}
