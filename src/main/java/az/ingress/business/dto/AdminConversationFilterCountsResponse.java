package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Numbers shown next to the admin chat history filters.
 */
public record AdminConversationFilterCountsResponse(
    @Schema(description = "Conversations handed off to the operators")
    long handedOff,
    @Schema(description = "Distinct questions the AI found no answer to")
    long unansweredQuestions,
    @Schema(description = "Conversations with a \"No\" on an AI answer")
    long negativeFeedback,
    @Schema(description = "Conversations rated with 1 or 2 stars")
    long lowRating) {
}
