package az.ingress.core.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Base class of domain exceptions. {@code messageKey} points to a localized text in {@code messages*.properties}.
 */
@Getter
public abstract class ChatbotException extends RuntimeException {

    private final HttpStatus status;
    private final String messageKey;
    private final transient Object[] messageArgs;

    protected ChatbotException(HttpStatus status, String messageKey, Object... messageArgs) {
        super(messageKey);
        this.status = status;
        this.messageKey = messageKey;
        this.messageArgs = messageArgs;
    }
}
