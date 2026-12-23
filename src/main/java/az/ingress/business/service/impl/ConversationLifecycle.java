package az.ingress.business.service.impl;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.Conversation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

import static az.ingress.core.enums.CloseReason.CUSTOMER_INACTIVE;
import static az.ingress.core.enums.CloseReason.EXPIRED;
import static az.ingress.core.enums.ConversationStatus.AI_ACTIVE;
import static az.ingress.core.enums.ConversationStatus.WITH_OPERATOR;

/**
 * Time rules of a conversation (no cron — applied whenever a conversation is opened or a request touches it):
 * <ul>
 *   <li>a conversation with the AI expires {@code ai-session-duration} after it was created;</li>
 *   <li>a conversation with an operator is closed when the customer has not written for {@code customer-reply-timeout}
 *   after the operator's last reply; a conversation waiting in the queue is never closed automatically;</li>
 *   <li>a closed conversation is shown to the customer for {@code closed-view-duration} after closing.</li>
 * </ul>
 * An automatic close is dated at the moment the rule was reached, not when it was detected.
 */
@Component
@RequiredArgsConstructor
public class ConversationLifecycle {

    static final String SYSTEM = "system";

    private final ChatbotProperties properties;
    private final Clock clock;

    /**
     * The operator's last reply that the customer has not answered yet; null if there is none.
     */
    private static Instant customerInactiveSince(Conversation conversation) {
        Instant reply = conversation.getLastOperatorReplyAt();
        if (conversation.getStatus() != WITH_OPERATOR || reply == null) {
            return null;
        }
        Instant customer = conversation.getLastCustomerMessageAt();
        return customer == null || customer.isBefore(reply) ? reply : null;
    }

    public Instant now() {
        return clock.instant();
    }

    public Instant aiSessionEnd(Instant createdAt) {
        return createdAt.plus(properties.conversation().aiSessionDuration());
    }

    /**
     * Closes the conversation if a time rule is reached. The caller must hold the entity in a write transaction.
     *
     * @return true if the conversation was closed now
     */
    public boolean closeIfTimedOut(Conversation conversation) {
        Instant now = now();
        if (conversation.getStatus() == AI_ACTIVE && !now.isBefore(conversation.getExpiresAt())) {
            conversation.close(EXPIRED, conversation.getExpiresAt(), SYSTEM);
            return true;
        }
        Instant inactiveSince = customerInactiveSince(conversation);
        if (inactiveSince != null) {
            Instant deadline = inactiveSince.plus(properties.conversation().customerReplyTimeout());
            if (!now.isBefore(deadline)) {
                conversation.close(CUSTOMER_INACTIVE, deadline, SYSTEM);
                return true;
            }
        }
        return false;
    }

    /**
     * The AI session is over, whether or not the conversation has been closed for it yet.
     */
    public boolean isAiSessionOver(Conversation conversation) {
        return conversation.getStatus() != AI_ACTIVE || !now().isBefore(conversation.getExpiresAt());
    }

    /**
     * Open, or closed less than {@code closed-view-duration} ago.
     */
    public boolean isVisibleToCustomer(Conversation conversation) {
        return !conversation.isClosed()
            || now().isBefore(conversation.getClosedAt().plus(properties.conversation().closedViewDuration()));
    }
}
