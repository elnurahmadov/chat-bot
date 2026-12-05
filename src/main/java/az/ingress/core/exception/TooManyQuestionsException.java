package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

public class TooManyQuestionsException extends ChatbotException {

    public TooManyQuestionsException(int maxInFlight) {
        super(HttpStatus.TOO_MANY_REQUESTS, "error.question.too-many", maxInFlight);
    }
}
