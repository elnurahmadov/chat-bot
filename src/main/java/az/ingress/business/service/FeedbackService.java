package az.ingress.business.service;

import az.ingress.business.dto.FeedbackRequest;
import az.ingress.business.dto.FeedbackResponse;
import az.ingress.core.security.EmployeeContext;

import java.util.UUID;

/**
 * Thumbs up / down feedback on assistant answers (Phase 1 KPI: positive feedback ratio).
 */
public interface FeedbackService {

    /**
     * Rates an assistant answer in the employee's own conversation. A message of another employee is reported as not
     * found; a question (user message) cannot be rated. Rating the same answer again replaces the previous feedback:
     * the old row is soft-deleted and kept as history. The comment is PII-masked before it is stored.
     */
    FeedbackResponse rate(EmployeeContext employee, UUID messageId, FeedbackRequest request);
}
