package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * The audio format is not one of webm, ogg, wav, mp3, mp4 / m4a.
 */
public class SpeechFormatNotSupportedException extends ChatbotException {

    public SpeechFormatNotSupportedException() {
        super(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "error.speech.unsupported-format");
    }
}
