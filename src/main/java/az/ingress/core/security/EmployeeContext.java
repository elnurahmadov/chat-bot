package az.ingress.core.security;

/**
 * The authenticated employee making the request. Controllers receive it as a method parameter.
 * Department, roles and access level will be added once the authentication source is decided.
 */
public record EmployeeContext(String username) {
}
