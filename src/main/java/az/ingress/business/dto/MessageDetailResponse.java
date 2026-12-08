package az.ingress.business.dto;

import az.ingress.core.entity.MessageRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A message as operators and admins see it: with the sources of AI answers and the author of operator replies.
 */
public record MessageDetailResponse(
    UUID id,
    @Schema(description = "USER (customer), ASSISTANT (AI), OPERATOR or SYSTEM (notice, e.g. forwarded to an operator)")
    MessageRole role,
    @Schema(description = "Message text. Untrusted model output: the UI must escape it")
    String content,
    @Schema(description = "Operator who wrote an OPERATOR message")
    String operatorUsername,
    @Schema(description = "Documents retrieved for an AI answer")
    List<SourceResponse> sources,
    Instant createdAt) {
}
