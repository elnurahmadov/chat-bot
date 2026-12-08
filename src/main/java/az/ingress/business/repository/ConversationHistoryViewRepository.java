package az.ingress.business.repository;

import az.ingress.core.entity.ConversationHistoryView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;

/**
 * Admin chat history: all conversations, soft-deleted ones included. Read only.
 */
public interface ConversationHistoryViewRepository extends JpaRepository<ConversationHistoryView, UUID> {

    Page<ConversationHistoryView> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // @formatter:off
    String HANDED_OFF = "c.handedOffAt is not null";
    String NEGATIVE_FEEDBACK = """
        exists (select 1 from Feedback f where f.chatMessage.conversationId = c.id
                and f.rating = az.ingress.core.entity.FeedbackRating.DOWN)""";
    String LOW_RATING = "exists (select 1 from ConversationRating r where r.conversationId = c.id and r.stars <= 2)";
    // @formatter:on

    /**
     * Conversations handed off to the operators.
     */
    @Query(value = "select c from ConversationHistoryView c where " + HANDED_OFF + " order by c.createdAt desc",
        countQuery = "select count(c) from ConversationHistoryView c where " + HANDED_OFF)
    Page<ConversationHistoryView> findHandedOff(Pageable pageable);

    @Query("select count(c) from ConversationHistoryView c where " + HANDED_OFF)
    long countHandedOff();

    /**
     * Conversations with a "No" (not helpful) on an AI answer.
     */
    @Query(value = "select c from ConversationHistoryView c where " + NEGATIVE_FEEDBACK + " order by c.createdAt desc",
        countQuery = "select count(c) from ConversationHistoryView c where " + NEGATIVE_FEEDBACK)
    Page<ConversationHistoryView> findWithNegativeFeedback(Pageable pageable);

    @Query("select count(c) from ConversationHistoryView c where " + NEGATIVE_FEEDBACK)
    long countWithNegativeFeedback();

    /**
     * Conversations rated with 1 or 2 stars.
     */
    @Query(value = "select c from ConversationHistoryView c where " + LOW_RATING + " order by c.createdAt desc",
        countQuery = "select count(c) from ConversationHistoryView c where " + LOW_RATING)
    Page<ConversationHistoryView> findWithLowRating(Pageable pageable);

    @Query("select count(c) from ConversationHistoryView c where " + LOW_RATING)
    long countWithLowRating();
}
