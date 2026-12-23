package az.ingress.business.dto;

import az.ingress.core.entity.ChatMessageSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A cited document. One entry per document even if several of its chunks were used.
 */
public record SourceResponse(UUID documentId, String title, Double score) {

    /**
     * Keeps the first (best ranked) chunk of every document, in rank order.
     */
    public static List<SourceResponse> distinctByDocument(List<ChatMessageSource> sources) {
        Map<Object, SourceResponse> byDocument = new LinkedHashMap<>();
        for (ChatMessageSource source : sources) {
            Object key = source.getDocumentId() != null ? source.getDocumentId() : source.getChunkId();
            byDocument.putIfAbsent(key, new SourceResponse(source.getDocumentId(), source.getDocumentTitle(), source.getScore()));
        }
        return new ArrayList<>(byDocument.values());
    }
}
