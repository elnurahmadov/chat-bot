package az.ingress.core.security;

/**
 * The bank operator answering handed-off conversations. Controllers receive it as a method parameter.
 */
public record OperatorContext(String username) {
}
