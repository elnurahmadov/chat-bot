package az.ingress.business.dto;

import az.ingress.core.entity.MessageRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * A message as the customer sees it: no sources, no operator name.
 */
public record ChatMessageResponse(
    UUID id,
    @Schema(description = "USER (customer), ASSISTANT (AI), OPERATOR or SYSTEM (notice, e.g. forwarded to an operator)")
    MessageRole role,
    @Schema(description = "Message text. Untrusted model / operator output: the UI must escape it")
    String content,
    Instant createdAt) {
}
