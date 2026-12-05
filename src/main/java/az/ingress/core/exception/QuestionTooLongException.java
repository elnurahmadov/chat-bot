package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

public class QuestionTooLongException extends ChatbotException {

    public QuestionTooLongException(int maxLength) {
        super(HttpStatus.BAD_REQUEST, "error.question.too-long", maxLength);
    }
}
