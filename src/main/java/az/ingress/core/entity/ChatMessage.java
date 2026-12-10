package az.ingress.core.entity;

import az.ingress.core.enums.MessageRole;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "chat_message")
@SQLRestriction("deleted = false")
public class ChatMessage extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
    private Conversation conversation;

    /**
     * Read-only copy of the foreign key: queries by conversation use the column directly, without joining
     * {@link Conversation} and its soft-delete filter (the admin history reads messages of deleted conversations).
     */
    @Column(name = "conversation_id", insertable = false, updatable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private MessageRole role;

    /**
     * Customer messages are always stored PII-masked.
     */
    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    /**
     * Author of an {@link MessageRole#OPERATOR} message.
     */
    @Column(name = "operator_username", length = 100)
    private String operatorUsername;

    @Column(name = "model_name", length = 100)
    private String modelName;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "latency_ms")
    private Long latencyMs;

    /**
     * Set on the reply stored when the AI found no answer: the id of the customer question it could not answer.
     */
    @Column(name = "unanswered_question_id", updatable = false)
    private UUID unansweredQuestionId;

    @ElementCollection
    @CollectionTable(name = "chat_message_source", joinColumns = @JoinColumn(name = "chat_message_id"))
    @OrderColumn(name = "position")
    private List<ChatMessageSource> sources = new ArrayList<>();
}
