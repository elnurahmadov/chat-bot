package az.ingress.business.dto;

/**
 * Filters of the admin chat history. Questions the AI found no answer to are listed separately
 * ({@code GET /api/v1/admin/conversations/unanswered-questions}).
 */
public enum AdminConversationFilter {

    /**
     * Handed off to the operators.
     */
    HANDED_OFF,

    /**
     * The customer answered "No" to "Was my answer helpful?" on an AI answer.
     */
    NEGATIVE_FEEDBACK,

    /**
     * Rated with 1 or 2 stars.
     */
    LOW_RATING
}
