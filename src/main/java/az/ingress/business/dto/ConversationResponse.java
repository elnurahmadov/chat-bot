package az.ingress.business.dto;

import az.ingress.core.entity.CloseReason;
import az.ingress.core.entity.ConversationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
    UUID id,
    String title,
    @Schema(description = "AI_ACTIVE, WAITING_OPERATOR, WITH_OPERATOR or CLOSED")
    ConversationStatus status,
    @Schema(description = "Set when CLOSED: RATED, EXPIRED, OPERATOR_CLOSED or CUSTOMER_INACTIVE")
    CloseReason closeReason,
    Instant createdAt,
    Instant updatedAt,
    @Schema(description = "End of the AI session; not used once the conversation is handed off to an operator")
    Instant expiresAt,
    Instant closedAt) {
}
