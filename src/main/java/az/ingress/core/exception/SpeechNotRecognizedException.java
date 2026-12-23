package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The audio file is empty or no speech was recognized in it.
 */
public class SpeechNotRecognizedException extends ChatbotException {

    public SpeechNotRecognizedException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "error.speech.not-recognized");
    }
}
