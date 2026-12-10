package az.ingress.business.dto;

import az.ingress.core.enums.DocumentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * A knowledge-base document. {@code fileAvailable} is false for documents uploaded before original files were stored.
 */
public record DocumentResponse(
    UUID id,
    String title,
    String fileName,
    String contentType,
    String department,
    String accessLevel,
    String language,
    DocumentStatus status,
    int chunkCount,
    String embeddingModel,
    String uploadedBy,
    int version,
    UUID previousVersionId,
    Instant createdAt,
    boolean fileAvailable) {
}
