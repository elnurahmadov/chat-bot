package az.ingress.core.entity;

public enum MessageRole {
    /**
     * Customer's message.
     */
    USER,
    /**
     * AI answer.
     */
    ASSISTANT,
    /**
     * Operator's reply.
     */
    OPERATOR,
    /**
     * Fixed notice of the system shown to the customer, e.g. "your question was forwarded to an operator".
     */
    SYSTEM
}
