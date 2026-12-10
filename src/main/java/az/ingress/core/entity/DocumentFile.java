package az.ingress.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.UUID;

/**
 * The original uploaded file of a {@link Document} version, kept so that admins can download what was indexed. Kept in a
 * separate table so that listing documents does not load file contents. Files of superseded and removed versions are kept
 * too (the document row is only soft-deleted).
 */
@Getter
@Setter
@Entity
@Table(name = "document_file")
@SQLRestriction("deleted = false")
public class DocumentFile extends BaseEntity {

    /**
     * Plain id, not a relation: {@link Document} rows of old versions are soft-deleted and filtered out.
     */
    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "content", nullable = false, updatable = false)
    private byte[] content;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;
}
