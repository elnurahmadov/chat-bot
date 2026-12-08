package az.ingress.business.dto;

import az.ingress.core.entity.ConversationStatus;

import java.time.Instant;
import java.util.UUID;

public record OperatorConversationResponse(
    UUID id,
    String customerId,
    String title,
    ConversationStatus status,
    String operatorUsername,
    Instant createdAt,
    Instant handedOffAt,
    Instant lastCustomerMessageAt,
    Instant lastOperatorReplyAt) {
}
