package az.ingress.business.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationRatingResponse(
    UUID id,
    UUID conversationId,
    int stars,
    String comment,
    Instant createdAt) {
}
