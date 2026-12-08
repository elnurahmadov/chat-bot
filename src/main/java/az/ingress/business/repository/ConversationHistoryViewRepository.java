package az.ingress.business.repository;

import az.ingress.core.entity.ConversationHistoryView;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Admin chat history: all conversations, soft-deleted ones included. Read only.
 */
public interface ConversationHistoryViewRepository extends JpaRepository<ConversationHistoryView, UUID> {

    Page<ConversationHistoryView> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
