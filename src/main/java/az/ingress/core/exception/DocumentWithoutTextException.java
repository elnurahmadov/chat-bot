package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The uploaded file is empty or contains no extractable text (e.g. a scanned PDF).
 */
public class DocumentWithoutTextException extends ChatbotException {

    public DocumentWithoutTextException() {
        super(HttpStatus.BAD_REQUEST, "error.document.no-text");
    }
}
