package az.ingress.core.entity;

/**
 * Lifecycle of a customer conversation. A customer has at most one conversation that is not {@link #CLOSED}.
 */
public enum ConversationStatus {
    /**
     * The AI answers. Closed automatically ({@link CloseReason#EXPIRED}) after {@code chatbot.conversation.ai-session-duration}.
     */
    AI_ACTIVE,
    /**
     * Handed off to the operators, nobody has taken it yet. Never closed automatically.
     */
    WAITING_OPERATOR,
    /**
     * Taken by one operator; only that operator can reply. Closed by the operator or after the customer's inactivity.
     */
    WITH_OPERATOR,
    /**
     * Finished; see {@link CloseReason}. Shown to the customer for {@code chatbot.conversation.closed-view-duration}.
     */
    CLOSED
}
