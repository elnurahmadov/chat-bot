package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

public record CreateConversationRequest(
        @Schema(description = "Optional conversation title", example = "Məzuniyyət qaydaları")
        @Size(max = 255)
        String title) {
}
