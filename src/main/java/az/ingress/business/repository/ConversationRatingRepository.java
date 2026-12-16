package az.ingress.business.repository;

import az.ingress.core.entity.ConversationRating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ConversationRatingRepository extends JpaRepository<ConversationRating, UUID> {

    List<ConversationRating> findAllByConversationIdIn(Collection<UUID> conversationIds);

    /**
     * The conversation already has an active (not soft-deleted) rating.
     */
    boolean existsByConversationId(UUID conversationId);
}
