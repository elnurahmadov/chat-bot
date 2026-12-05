package az.ingress.core.security;

import az.ingress.core.exception.UnauthenticatedException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * TEMPORARY: resolves {@link EmployeeContext} from the {@value #HEADER} request header.
 * The header is not verified and can be spoofed — replace with the real authentication (JWT) before any
 * non-local deployment. Controllers depend only on {@link EmployeeContext}, so only this class changes.
 */
public class HeaderEmployeeContextResolver implements HandlerMethodArgumentResolver {

    public static final String HEADER = "X-Employee-Username";
    private static final int MAX_USERNAME_LENGTH = 100;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return EmployeeContext.class.equals(parameter.getParameterType());
    }

    @Override
    public EmployeeContext resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                           NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        String username = webRequest.getHeader(HEADER);
        if (username == null || username.isBlank() || username.length() > MAX_USERNAME_LENGTH) {
            throw new UnauthenticatedException();
        }
        return new EmployeeContext(username.strip());
    }
}
