package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record ChatAnswerResponse(
        @Schema(description = "Conversation of this answer (new one if the request had none)")
        UUID conversationId,
        @Schema(description = "Id of the answer message (use it for feedback)")
        UUID messageId,
        @Schema(description = "Answer text. Untrusted model output: the UI must escape it")
        String answer,
        @Schema(description = "Documents the answer is based on; empty if no relevant document was found")
        List<SourceResponse> sources,
        @Schema(description = "Disclaimer to show under every answer")
        String disclaimer) {
}
