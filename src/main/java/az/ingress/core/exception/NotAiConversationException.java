package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * Feedback and rating are only for the conversation with the AI — not after it was handed off to an operator.
 */
public class NotAiConversationException extends ChatbotException {

    public NotAiConversationException() {
        super(HttpStatus.CONFLICT, "error.conversation.not-ai");
    }
}
