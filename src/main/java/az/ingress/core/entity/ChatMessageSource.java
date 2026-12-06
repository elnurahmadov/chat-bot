package az.ingress.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * A chunk that was retrieved and given to the LLM for an answer.
 */
@Getter
@Setter
@Embeddable
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageSource {

    @Column(name = "chunk_id", nullable = false)
    private UUID chunkId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "document_title", length = 255)
    private String documentTitle;

    @Column(name = "score")
    private Double score;

    /**
     * Chunk text at answer time (audit): chunks of old or removed documents are deleted from vector_store.
     */
    @Column(name = "chunk_content")
    private String chunkContent;
}
