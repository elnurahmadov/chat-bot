package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OperatorReplyRequest(
    @Schema(description = "Reply to the customer (max 2000 characters)", example = "Kartı mobil tətbiqdə sifariş edə bilərsiniz.")
    @NotBlank
    @Size(max = 2000)
    String content) {
}
