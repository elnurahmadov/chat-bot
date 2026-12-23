package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The LLM or embedding model server did not answer (down, timeout, ...).
 */
public class ModelUnavailableException extends ChatbotException {

    public ModelUnavailableException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "error.model.unavailable");
        initCause(cause);
    }
}
