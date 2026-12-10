package az.ingress.core.entity;

import az.ingress.core.enums.CloseReason;
import az.ingress.core.enums.ConversationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only view of the {@code conversation} table for the admin chat history. Unlike {@link Conversation} it is not
 * filtered by the soft-delete flag: the history shows conversations deleted in the employee phase too.
 */
@Getter
@Entity
@Immutable
@Table(name = "conversation")
public class ConversationHistoryView {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "employee_username")
    private String customerId;

    @Column(name = "title")
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private ConversationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "close_reason")
    private CloseReason closeReason;

    @Column(name = "operator_username")
    private String operatorUsername;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "handed_off_at")
    private Instant handedOffAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "deleted")
    private boolean deleted;
}
