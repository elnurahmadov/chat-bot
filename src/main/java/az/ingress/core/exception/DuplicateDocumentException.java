package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

import java.util.UUID;

public class DuplicateDocumentException extends ChatbotException {

    public DuplicateDocumentException(UUID existingDocumentId) {
        super(HttpStatus.CONFLICT, "error.document.duplicate", existingDocumentId);
    }
}
