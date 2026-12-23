package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The audio file is larger than {@code chatbot.speech.max-file-size}.
 */
public class SpeechTooLargeException extends ChatbotException {

    public SpeechTooLargeException() {
        super(HttpStatus.CONTENT_TOO_LARGE, "error.speech.too-large");
    }
}
