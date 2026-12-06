package az.ingress.business.dto;

import az.ingress.core.entity.FeedbackRating;

import java.time.Instant;
import java.util.UUID;

public record FeedbackResponse(
    UUID id,
    UUID messageId,
    FeedbackRating rating,
    String comment,
    Instant createdAt) {
}
