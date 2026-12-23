package az.ingress.business.service;

import az.ingress.business.dto.SpeechTranscriptionResponse;
import az.ingress.core.security.CustomerContext;
import org.springframework.web.multipart.MultipartFile;

/**
 * Voice input: turns a customer's recording into text. Does not send a question, stores nothing and does not touch the
 * conversation.
 */
public interface SpeechService {

    /**
     * @return the recognized text, cleaned and cut to the max question length
     */
    SpeechTranscriptionResponse transcribe(CustomerContext customer, MultipartFile audio);
}
