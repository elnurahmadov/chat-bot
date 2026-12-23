package az.ingress.business.service;

import az.ingress.business.dto.FeedbackRequest;
import az.ingress.business.dto.FeedbackResponse;
import az.ingress.core.security.CustomerContext;

import java.util.UUID;

/**
 * "Was my answer helpful? Yes / No" feedback on AI answers (KPI: positive feedback ratio).
 */
public interface FeedbackService {

    /**
     * Rates an AI answer in the customer's own conversation. A message of another customer is reported as not found;
     * only AI answers can be rated, and only while the conversation is with the AI (409 after the handoff or once it
     * is closed). Rating the same answer again replaces the previous feedback:
     * the old row is soft-deleted and kept as history. The comment is PII-masked before it is stored.
     */
    FeedbackResponse rate(CustomerContext customer, UUID messageId, FeedbackRequest request);
}
