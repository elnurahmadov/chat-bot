package az.ingress.business.dto;

/**
 * @param text recognized text, shown to the customer for checking before they send it as a question
 */
public record SpeechTranscriptionResponse(String text) {
}
