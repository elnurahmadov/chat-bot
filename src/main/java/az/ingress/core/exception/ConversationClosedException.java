package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * The conversation is closed (rated, expired, closed by the operator or after the customer's inactivity).
 */
public class ConversationClosedException extends ChatbotException {

    public ConversationClosedException(UUID id) {
        super(HttpStatus.CONFLICT, "error.conversation.closed", id);
    }
}
