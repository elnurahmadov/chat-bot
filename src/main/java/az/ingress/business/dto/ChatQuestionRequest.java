package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;

/** Max question length is checked by the service ({@code chatbot.guardrail.max-question-length}). */
public record ChatQuestionRequest(
        @Schema(description = "Existing conversation id; null starts a new conversation")
        UUID conversationId,
        @Schema(description = "The employee's question (max 500 characters)", example = "İllik məzuniyyət neçə gündür?")
        @NotBlank
        String question) {
}
