package az.ingress.business.repository;

import az.ingress.core.entity.ConversationRating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ConversationRatingRepository extends JpaRepository<ConversationRating, UUID> {

    List<ConversationRating> findAllByConversationIdIn(Collection<UUID> conversationIds);
}
