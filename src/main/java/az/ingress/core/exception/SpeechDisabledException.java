package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * Voice input is switched off ({@code chatbot.speech.enabled=false}).
 */
public class SpeechDisabledException extends ChatbotException {

    public SpeechDisabledException() {
        super(HttpStatus.NOT_FOUND, "error.speech.unavailable");
    }
}
