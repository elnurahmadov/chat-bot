package az.ingress.business.repository;

import az.ingress.core.entity.Feedback;
import az.ingress.core.entity.FeedbackRating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {

    /**
     * The active feedback of an answer (soft-deleted rows are filtered by the entity).
     */
    Optional<Feedback> findByChatMessageId(UUID chatMessageId);

    /**
     * Active feedback with the given rating on any of the messages.
     */
    List<Feedback> findAllByChatMessageIdInAndRating(Collection<UUID> chatMessageIds, FeedbackRating rating);
}
