package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The speech-to-text server did not answer (down, timeout, ...).
 */
public class SpeechUnavailableException extends ChatbotException {

    public SpeechUnavailableException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "error.speech.unavailable");
        initCause(cause);
    }
}
