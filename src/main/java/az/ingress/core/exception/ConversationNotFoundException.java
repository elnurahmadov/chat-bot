package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Thrown both when a conversation does not exist and when the caller may not see it (another customer's
 * conversation, another operator's conversation), so that ids cannot be probed.
 */
public class ConversationNotFoundException extends ChatbotException {

    public ConversationNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "error.conversation.not-found", id);
    }
}
