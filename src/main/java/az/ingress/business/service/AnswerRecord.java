package az.ingress.business.service;

import az.ingress.core.entity.ChatMessageSource;
import java.util.List;

/** Assistant answer with the audit data to store. {@code modelName} and token counts are null when no LLM was called. */
public record AnswerRecord(
        String content,
        String modelName,
        Integer promptTokens,
        Integer completionTokens,
        long latencyMs,
        List<ChatMessageSource> sources) {
}
