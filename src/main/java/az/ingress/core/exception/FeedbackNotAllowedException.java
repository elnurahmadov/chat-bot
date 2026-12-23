package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

/**
 * Feedback can only be given on assistant answers, not on the customer's own questions.
 */
public class FeedbackNotAllowedException extends ChatbotException {

    public FeedbackNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "error.feedback.not-an-answer");
    }
}
