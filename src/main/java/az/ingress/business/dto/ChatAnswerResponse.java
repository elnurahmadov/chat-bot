package az.ingress.business.dto;

import az.ingress.core.enums.ConversationStatus;
import az.ingress.core.enums.MessageRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record ChatAnswerResponse(
    UUID conversationId,
    @Schema(description = "Status after this question; WAITING_OPERATOR / WITH_OPERATOR: an operator will answer")
    ConversationStatus conversationStatus,
    @Schema(description = "Id of the reply message (use it for feedback on an ASSISTANT answer); null when an operator will answer")
    UUID messageId,
    @Schema(description = "ASSISTANT (AI answer) or SYSTEM (notice that the question was forwarded to an operator); null when an "
        + "operator will answer")
    MessageRole role,
    @Schema(description = "Reply text. Untrusted model output: the UI must escape it")
    String answer,
    @Schema(description = "Disclaimer to show under an AI answer; null for other replies")
    String disclaimer,
    @Schema(description = "true when the customer said goodbye: the conversation is now CLOSED (CUSTOMER_ENDED) and the UI "
        + "offers the star rating (POST /conversations/{id}/rating); false otherwise")
    boolean ratingRequested) {
}
