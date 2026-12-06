package az.ingress.business.dto;

import az.ingress.core.entity.FeedbackRating;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FeedbackRequest(
    @Schema(description = "UP = helpful, DOWN = not helpful", example = "DOWN")
    @NotNull
    FeedbackRating rating,
    @Schema(description = "Optional comment (max 1000 characters); personal data is masked before it is stored",
        example = "Sənəddə 14 gün yazılıb, cavab səhvdir.")
    @Size(max = 1000)
    String comment) {
}
