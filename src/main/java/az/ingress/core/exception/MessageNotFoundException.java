package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Thrown both when a message does not exist and when it belongs to another customer's conversation,
 * so that other customers' message ids cannot be probed.
 */
public class MessageNotFoundException extends ChatbotException {

    public MessageNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "error.message.not-found", id);
    }
}
