package az.ingress.core.exception;

import org.springframework.http.HttpStatus;

public class UnauthenticatedException extends ChatbotException {

    public UnauthenticatedException() {
        super(HttpStatus.UNAUTHORIZED, "error.unauthenticated");
    }
}
