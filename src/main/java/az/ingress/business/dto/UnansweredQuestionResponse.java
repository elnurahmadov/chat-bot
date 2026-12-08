package az.ingress.business.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * A question the AI found no answer to, with how often it was asked. Questions are the same when they differ only in
 * letter case, spaces and the punctuation at the end.
 */
public record UnansweredQuestionResponse(
    @Schema(description = "The question as it was last asked (PII-masked)")
    String question,
    @Schema(description = "How many times it was asked")
    long timesAsked,
    Instant lastAskedAt) {
}
