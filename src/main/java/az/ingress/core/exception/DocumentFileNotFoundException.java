package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Thrown when an active document has no stored file: it was uploaded before original files were stored.
 */
public class DocumentFileNotFoundException extends ChatbotException {

    public DocumentFileNotFoundException(UUID documentId) {
        super(HttpStatus.NOT_FOUND, "error.document.file-not-found", documentId);
    }
}
