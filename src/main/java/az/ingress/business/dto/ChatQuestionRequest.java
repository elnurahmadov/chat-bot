package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Max question length is checked by the service ({@code chatbot.guardrail.max-question-length}).
 */
public record ChatQuestionRequest(
    @Schema(description = "The customer's open conversation (from POST /api/v1/conversations/current)")
    @NotNull
    UUID conversationId,
    @Schema(description = "The customer's question (max 500 characters)", example = "Kredit kartı necə sifariş edilir?")
    @NotBlank
    String question) {
}
