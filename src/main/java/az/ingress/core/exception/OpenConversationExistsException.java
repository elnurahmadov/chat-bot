package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * A customer has at most one open conversation; a new one can be started only after it is closed.
 */
public class OpenConversationExistsException extends ChatbotException {

    public OpenConversationExistsException() {
        super(HttpStatus.CONFLICT, "error.conversation.open-exists");
    }
}
