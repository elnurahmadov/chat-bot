package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The customer's previous recording is still being transcribed.
 */
public class SpeechBusyException extends ChatbotException {

    public SpeechBusyException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "error.speech.busy");
    }
}
