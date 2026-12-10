package az.ingress.core.entity;

import az.ingress.core.enums.FeedbackRating;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * Feedback of an employee on an assistant answer. At most one active row per answer: a new rating soft-deletes the
 * previous one, so the history stays in the database.
 */
@Getter
@Setter
@Entity
@Table(name = "feedback")
@SQLRestriction("deleted = false")
public class Feedback extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chat_message_id", nullable = false, updatable = false)
    private ChatMessage chatMessage;

    @Column(name = "employee_username", nullable = false, updatable = false, length = 100)
    private String employeeUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "rating", nullable = false, length = 10)
    private FeedbackRating rating;

    /**
     * Always stored PII-masked.
     */
    @Column(name = "comment", length = 1000)
    private String comment;
}
