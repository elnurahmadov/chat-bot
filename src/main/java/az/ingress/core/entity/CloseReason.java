package az.ingress.core.entity;

public enum CloseReason {
    /**
     * The customer rated the conversation with the AI.
     */
    RATED,
    /**
     * The AI session time ran out.
     */
    EXPIRED,
    /**
     * Closed by the operator.
     */
    OPERATOR_CLOSED,
    /**
     * The customer did not write after the operator's last reply within {@code chatbot.conversation.customer-reply-timeout}.
     */
    CUSTOMER_INACTIVE
}
