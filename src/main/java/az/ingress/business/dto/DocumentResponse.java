package az.ingress.business.dto;

import az.ingress.core.entity.DocumentStatus;
import java.time.Instant;
import java.util.UUID;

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
        Instant createdAt) {
}
