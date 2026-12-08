package az.ingress.business.service;

import az.ingress.business.dto.AdminConversationFilter;
import az.ingress.business.dto.AdminConversationFilterCountsResponse;
import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.AdminMessageResponse;
import az.ingress.business.dto.UnansweredQuestionResponse;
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
     * Conversations, newest first, with the customer's rating; all of them when {@code filter} is null.
     */
    Page<AdminConversationResponse> list(AdminContext admin, AdminConversationFilter filter, Pageable pageable);

    /**
     * The numbers shown next to the filters.
     */
    AdminConversationFilterCountsResponse filterCounts(AdminContext admin);

    /**
     * Questions the AI found no answer to (handed off to the operators), most often asked first. Questions that differ
     * only in letter case, spaces and the punctuation at the end are counted together. Questions not about the bank and
     * greetings are not included.
     */
    Page<UnansweredQuestionResponse> unansweredQuestions(AdminContext admin, Pageable pageable);

    /**
     * Messages of any conversation, oldest first, with sources, operator names, the questions the AI found no answer to
     * and the AI answers marked as not helpful.
     */
    List<AdminMessageResponse> getMessages(AdminContext admin, UUID id);
}
