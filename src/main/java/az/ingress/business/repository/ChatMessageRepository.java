package az.ingress.business.repository;

import az.ingress.core.entity.ChatMessage;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    List<ChatMessage> findAllByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    /**
     * Newest first — used to load the last N messages as chat history.
     */
    List<ChatMessage> findByConversationIdOrderByCreatedAtDesc(UUID conversationId, Limit limit);

    /**
     * A message of the employee's own, not deleted conversation; empty for anyone else's message.
     */
    @Query("""
        select m from ChatMessage m join m.conversation c
        where m.id = :id and c.employeeUsername = :username and c.deleted = false
        """)
    Optional<ChatMessage> findOwn(@Param("id") UUID id, @Param("username") String username);
}
