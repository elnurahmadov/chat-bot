package az.ingress.business.dto;

import az.ingress.core.entity.CloseReason;
import az.ingress.core.entity.ConversationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

public record AdminConversationResponse(
    UUID id,
    String customerId,
    String title,
    ConversationStatus status,
    CloseReason closeReason,
    @Schema(description = "Operator who has (or had) the conversation")
    String operatorUsername,
    Instant createdAt,
    Instant handedOffAt,
    Instant closedAt,
    @Schema(description = "Soft-deleted (hidden from the customer, kept for history)")
    boolean deleted,
    @Schema(description = "The customer's 1-5 star rating, if the conversation was rated")
    Short ratingStars,
    @Schema(description = "The customer's comment to the rating (PII-masked)")
    String ratingComment) {

    public AdminConversationResponse withRating(Short stars, String comment) {
        return new AdminConversationResponse(id, customerId, title, status, closeReason, operatorUsername, createdAt,
            handedOffAt, closedAt, deleted, stars, comment);
    }
}
