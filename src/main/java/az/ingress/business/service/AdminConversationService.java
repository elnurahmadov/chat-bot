package az.ingress.business.service;

import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.core.security.AdminContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

/**
 * Chat history for admins: how the AI and the operators answered. Read only; soft-deleted conversations are included.
 */
public interface AdminConversationService {

    /**
     * All conversations, newest first.
     */
    Page<AdminConversationResponse> list(AdminContext admin, Pageable pageable);

    /**
     * Messages of any conversation, oldest first, with sources and operator names.
     */
    List<MessageDetailResponse> getMessages(AdminContext admin, UUID id);
}
