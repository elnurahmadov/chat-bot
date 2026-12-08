package az.ingress.business.service;

import az.ingress.core.entity.ChatMessageSource;

import java.util.List;
import java.util.UUID;

/**
 * Assistant answer with the audit data to store. {@code modelName} and token counts are null when no LLM was called.
 * {@code unansweredQuestionId} is set when the AI found no answer to that question.
 */
public record AnswerRecord(
    String content,
    String modelName,
    Integer promptTokens,
    Integer completionTokens,
    long latencyMs,
    List<ChatMessageSource> sources,
    UUID unansweredQuestionId) {

    public AnswerRecord(String content, String modelName, Integer promptTokens, Integer completionTokens, long latencyMs,
                        List<ChatMessageSource> sources) {
        this(content, modelName, promptTokens, completionTokens, latencyMs, sources, null);
    }

    /**
     * The same reply, marked as the outcome of a question the AI could not answer.
     */
    public AnswerRecord unanswered(UUID questionId) {
        return new AnswerRecord(content, modelName, promptTokens, completionTokens, latencyMs, sources, questionId);
    }
}
