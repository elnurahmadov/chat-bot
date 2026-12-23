package az.ingress.core.security;

/**
 * The knowledge-base / chat-history administrator. Controllers receive it as a method parameter.
 */
public record AdminContext(String username) {
}
