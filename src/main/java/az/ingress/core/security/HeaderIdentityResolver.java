package az.ingress.core.security;

import az.ingress.core.exception.UnauthenticatedException;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * TEMPORARY: the single place where the caller's identity is read. Resolves {@link CustomerContext},
 * {@link OperatorContext} and {@link AdminContext} from unverified request headers, which can be spoofed — replace
 * with the real authentication (JWT) before any non-local deployment. Controllers depend only on the context
 * records, so only this class changes.
 */
public class HeaderIdentityResolver implements HandlerMethodArgumentResolver {

    public static final String CUSTOMER_HEADER = "X-Customer-Id";
    public static final String OPERATOR_HEADER = "X-Operator-Username";
    public static final String ADMIN_HEADER = "X-Admin-Username";
    private static final int MAX_LENGTH = 100;

    private static String requiredHeader(NativeWebRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
            throw new UnauthenticatedException();
        }
        return value.strip();
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        Class<?> type = parameter.getParameterType();
        return type == CustomerContext.class || type == OperatorContext.class || type == AdminContext.class;
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Class<?> type = parameter.getParameterType();
        if (type == CustomerContext.class) {
            return new CustomerContext(requiredHeader(webRequest, CUSTOMER_HEADER));
        }
        if (type == OperatorContext.class) {
            return new OperatorContext(requiredHeader(webRequest, OPERATOR_HEADER));
        }
        return new AdminContext(requiredHeader(webRequest, ADMIN_HEADER));
    }
}
