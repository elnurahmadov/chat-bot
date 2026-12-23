package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Another operator has taken the conversation first.
 */
public class ConversationAlreadyTakenException extends ChatbotException {

    public ConversationAlreadyTakenException(UUID id) {
        super(HttpStatus.CONFLICT, "error.conversation.already-taken", id);
    }
}
