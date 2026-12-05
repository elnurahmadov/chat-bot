package az.ingress.business.dto;

import az.ingress.core.entity.MessageRole;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChatMessageResponse(
        UUID id,
        MessageRole role,
        String content,
        List<SourceResponse> sources,
        Instant createdAt) {
}
