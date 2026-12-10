package az.ingress.core.entity;

import az.ingress.core.enums.CloseReason;
import az.ingress.core.enums.ConversationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "conversation")
@SQLRestriction("deleted = false")
public class Conversation extends BaseEntity {

    /**
     * Customer id of the owner. The column name is kept from the employee phase.
     */
    @Column(name = "employee_username", nullable = false, length = 100)
    private String employeeUsername;

    @Column(name = "title", length = 255)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ConversationStatus status = ConversationStatus.AI_ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "close_reason", length = 30)
    private CloseReason closeReason;

    /**
     * End of the AI session (creation + {@code chatbot.conversation.ai-session-duration}).
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by", length = 100)
    private String closedBy;

    @Column(name = "handed_off_at")
    private Instant handedOffAt;

    /**
     * Operator who has taken the conversation; null while it waits in the queue.
     */
    @Column(name = "operator_username", length = 100)
    private String operatorUsername;

    @Column(name = "last_customer_message_at")
    private Instant lastCustomerMessageAt;

    @Column(name = "last_operator_reply_at")
    private Instant lastOperatorReplyAt;

    public boolean isClosed() {
        return status == ConversationStatus.CLOSED;
    }

    public boolean isWithOperators() {
        return status == ConversationStatus.WAITING_OPERATOR || status == ConversationStatus.WITH_OPERATOR;
    }

    public void close(CloseReason reason, Instant at, String by) {
        this.status = ConversationStatus.CLOSED;
        this.closeReason = reason;
        this.closedAt = at;
        this.closedBy = by;
    }
}
