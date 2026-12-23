package az.ingress.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.UUID;

/**
 * The customer's 1-5 star rating of a conversation with the AI. Rating closes the conversation, so there is one
 * rating per conversation.
 */
@Getter
@Setter
@Entity
@Table(name = "conversation_rating")
@SQLRestriction("deleted = false")
public class ConversationRating extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    /**
     * Read-only copy of the foreign key: the admin history queries ratings without joining {@link Conversation} and its
     * soft-delete filter.
     */
    @Column(name = "conversation_id", insertable = false, updatable = false)
    private UUID conversationId;

    @Column(name = "customer_id", nullable = false, updatable = false, length = 100)
    private String customerId;

    @Column(name = "stars", nullable = false)
    private short stars;

    /**
     * Always stored PII-masked.
     */
    @Column(name = "comment", length = 1000)
    private String comment;
}
