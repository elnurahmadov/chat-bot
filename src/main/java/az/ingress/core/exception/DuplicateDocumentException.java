package az.ingress.core.exception;

import java.util.UUID;
import org.springframework.http.HttpStatus;

public class DuplicateDocumentException extends ChatbotException {

    public DuplicateDocumentException(UUID existingDocumentId) {
        super(HttpStatus.CONFLICT, "error.document.duplicate", existingDocumentId);
    }
}
