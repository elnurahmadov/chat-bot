package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RateConversationRequest(
    @Schema(description = "1 to 5 stars", example = "5")
    @NotNull
    @Min(1)
    @Max(5)
    Integer stars,
    @Schema(description = "Optional comment (max 1000 characters); personal data is masked before it is stored",
        example = "Cavablar aydın idi.")
    @Size(max = 1000)
    String comment) {
}
