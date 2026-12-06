package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Thrown when a document does not exist or is no longer active (superseded or removed).
 */
public class DocumentNotFoundException extends ChatbotException {

    public DocumentNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "error.document.not-found", id);
    }
}
