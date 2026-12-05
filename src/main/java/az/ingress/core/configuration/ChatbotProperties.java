package az.ingress.core.configuration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Custom application properties, prefix {@code chatbot}. */
@Validated
@ConfigurationProperties(prefix = "chatbot")
public record ChatbotProperties(
        @Valid @NotNull Rag rag,
        @Valid @NotNull Chat chat,
        @Valid @NotNull Guardrail guardrail,
        @Valid @NotNull Ingestion ingestion,
        @Valid @NotNull Access access) {

    /**
     * @param topK                max number of chunks given to the LLM
     * @param similarityThreshold min similarity (0..1) for a chunk to be used
     */
    public record Rag(@Min(1) int topK, @DecimalMin("0.0") @DecimalMax("1.0") double similarityThreshold) {
    }

    /** @param maxHistoryMessages previous messages of the conversation sent to the LLM */
    public record Chat(@Min(0) int maxHistoryMessages) {
    }

    /**
     * @param maxQuestionLength      max question length in characters
     * @param maxInFlightQuestions   max questions of one employee being answered at the same time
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
     * TEMPORARY until the access model is decided (decisions.md O2): access levels every employee may read.
     */
    public record Access(@NotEmpty List<String> defaultEmployeeAccessLevels) {
    }
}
