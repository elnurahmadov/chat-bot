package az.ingress.business.repository;

import az.ingress.core.entity.Feedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FeedbackRepository extends JpaRepository<Feedback, UUID> {

    /**
     * The active feedback of an answer (soft-deleted rows are filtered by the entity).
     */
    Optional<Feedback> findByChatMessageId(UUID chatMessageId);
}
