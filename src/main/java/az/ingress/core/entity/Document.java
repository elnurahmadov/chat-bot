package az.ingress.core.entity;

import az.ingress.core.enums.DocumentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.UUID;

/**
 * A knowledge-base document. Its chunks live in {@code vector_store} (Spring AI VectorStore) with
 * {@code documentId = id} in their metadata.
 */
@Getter
@Setter
@Entity
@Table(name = "document")
@SQLRestriction("deleted = false")
public class Document extends BaseEntity {

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(name = "department", length = 100)
    private String department;

    @Column(name = "access_level", nullable = false, length = 50)
    private String accessLevel;

    @Column(name = "language", length = 5)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DocumentStatus status;

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    @Column(name = "embedding_model", nullable = false, length = 100)
    private String embeddingModel;

    @Column(name = "uploaded_by", nullable = false, length = 100)
    private String uploadedBy;

    @Column(name = "version", nullable = false)
    private int version = 1;

    /**
     * Previous version of this document (soft-deleted, {@link DocumentStatus#SUPERSEDED}); null for version 1.
     */
    @Column(name = "previous_version_id")
    private UUID previousVersionId;
}
