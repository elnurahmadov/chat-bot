package az.ingress.business.dto;

import az.ingress.core.enums.MessageRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A message in the admin chat history: as operators see it, plus the marks used by the history filters.
 */
public record AdminMessageResponse(
    UUID id,
    @Schema(description = "USER (customer), ASSISTANT (AI), OPERATOR or SYSTEM (notice, e.g. forwarded to an operator)")
    MessageRole role,
    @Schema(description = "Message text. Untrusted model output: the UI must escape it")
    String content,
    @Schema(description = "Operator who wrote an OPERATOR message")
    String operatorUsername,
    @Schema(description = "Documents retrieved for an AI answer")
    List<SourceResponse> sources,
    Instant createdAt,
    @Schema(description = "A customer question the AI found no answer to")
    boolean unansweredByAi,
    @Schema(description = "An AI answer the customer marked as not helpful (\"No\")")
    boolean negativeFeedback,
    @Schema(description = "The customer's comment to the \"No\" feedback (PII-masked); null when none was written")
    String negativeFeedbackComment) {

    public static AdminMessageResponse of(MessageDetailResponse message, boolean unansweredByAi, boolean negativeFeedback,
                                          String negativeFeedbackComment) {
        return new AdminMessageResponse(message.id(), message.role(), message.content(), message.operatorUsername(),
            message.sources(), message.createdAt(), unansweredByAi, negativeFeedback, negativeFeedbackComment);
    }
}
