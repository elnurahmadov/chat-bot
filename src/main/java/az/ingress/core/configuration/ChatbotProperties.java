package az.ingress.core.configuration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Custom application properties, prefix {@code chatbot}.
 */
@Validated
@ConfigurationProperties(prefix = "chatbot")
public record ChatbotProperties(
    @Valid @NotNull Rag rag,
    @Valid @NotNull Chat chat,
    @Valid @NotNull Guardrail guardrail,
    @Valid @NotNull Ingestion ingestion,
    @Valid @NotNull Conversation conversation,
    @Valid @NotNull Speech speech) {

    /**
     * @param topK                max number of chunks given to the LLM
     * @param similarityThreshold     min similarity (0..1) for a chunk to be used
     * @param includePreviousQuestion a BANK_RELATED question the new question alone found no chunks for is searched again
     *                                with the customer's previous question + the new one, so that short follow-ups
     *                                ("bəs məbləğ?") find their chunks; search only. false: direct handoff
     */
    public record Rag(@Min(1) int topK, @DecimalMin("0.0") @DecimalMax("1.0") double similarityThreshold,
                      @DefaultValue("true") boolean includePreviousQuestion) {
    }

    /**
     * @param maxHistoryMessages previous messages of the conversation sent to the LLM
     */
    public record Chat(@Min(0) int maxHistoryMessages) {
    }

    /**
     * @param maxQuestionLength    max question length in characters
     * @param maxInFlightQuestions max questions of one customer being answered at the same time
     */
    public record Guardrail(@Min(1) int maxQuestionLength, @Min(1) int maxInFlightQuestions) {
    }

    /**
     * @param chunkSize          target chunk size in tokens
     * @param chunkOverlap       overlap between neighbouring chunks in tokens
     * @param defaultAccessLevel access level of uploaded documents when none is given
     * @param embeddingModelName name of the embedding model, stored with every document and chunk
     */
    public record Ingestion(@Min(50) int chunkSize, @Min(0) int chunkOverlap, @NotBlank String defaultAccessLevel,
                            @NotBlank String embeddingModelName) {
    }

    /**
     * Time rules of a conversation. Checked when the conversation is opened or a request touches it — no cron.
     *
     * @param aiSessionDuration     how long a conversation with the AI stays open, counted from its creation
     * @param closedViewDuration    how long a closed conversation is still shown to the customer, counted from closing
     * @param customerReplyTimeout  a conversation with an operator is closed when the customer has not written for this
     *                              long after the operator's last reply
     */
    public record Conversation(@NotNull Duration aiSessionDuration, @NotNull Duration closedViewDuration,
                               @NotNull Duration customerReplyTimeout) {
    }

    /**
     * Voice input: the customer's recording is turned into text by a self-hosted, OpenAI-compatible server.
     *
     * @param enabled     false: the endpoint answers 404
     * @param baseUrl     address of the speech-to-text server, without {@code /v1}
     * @param model       model name sent to the server
     * @param maxFileSize max size of a recording
     * @param timeout     max time to wait for the text
     */
    public record Speech(@DefaultValue("true") boolean enabled, @NotBlank String baseUrl, @NotBlank String model,
                         @DefaultValue("5MB") @NotNull DataSize maxFileSize, @NotNull Duration timeout) {
    }
}
