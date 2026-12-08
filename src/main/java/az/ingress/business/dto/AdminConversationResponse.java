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
    boolean deleted) {
}
