package az.ingress.core.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

/**
 * Thrown both when a conversation does not exist and when it belongs to another employee,
 * so that other employees' conversation ids cannot be probed.
 */
public class ConversationNotFoundException extends ChatbotException {

    public ConversationNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "error.conversation.not-found", id);
    }
}
