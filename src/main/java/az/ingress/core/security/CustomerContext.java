package az.ingress.core.security;

/**
 * The bank customer using the chat. Controllers receive it as a method parameter (see {@link HeaderIdentityResolver}).
 *
 * @param customerId customer id from the bank application; stored in the {@code employee_username} columns
 */
public record CustomerContext(String customerId) {
}
