package az.ingress.business.repository;

import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.MessageRole;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    List<ChatMessage> findAllByConversationIdOrderByCreatedAtAsc(UUID conversationId);

    /**
     * Newest first — used to load the last N messages of the given roles as chat history.
     */
    List<ChatMessage> findByConversationIdAndRoleInOrderByCreatedAtDesc(UUID conversationId, Collection<MessageRole> roles,
                                                                         Limit limit);

    /**
     * A message of the customer's own, not deleted conversation; empty for anyone else's message.
     */
    @Query("""
        select m from ChatMessage m join fetch m.conversation c
        where m.id = :id and c.employeeUsername = :customerId and c.deleted = false
        """)
    Optional<ChatMessage> findOwn(@Param("id") UUID id, @Param("customerId") String customerId);

    /**
     * Every customer question the AI found no answer to (one row per time it was asked), deleted conversations included.
     */
    @Query("""
        select q.content as content, q.createdAt as createdAt
        from ChatMessage reply join ChatMessage q on q.id = reply.unansweredQuestionId
        """)
    List<UnansweredQuestion> findUnansweredQuestions();

    interface UnansweredQuestion {

        String getContent();

        Instant getCreatedAt();
    }
}
