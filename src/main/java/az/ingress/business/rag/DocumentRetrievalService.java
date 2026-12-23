package az.ingress.business.rag;

import az.ingress.core.configuration.ChatbotProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Finds the chunks relevant to a question. The chatbot serves customers only, so every active document of the
 * knowledge base is searched; the {@code accessLevel} chunk metadata is kept but not used (decision 2026-12-08).
 * Superseded and removed documents have no chunks in the vector store.
 */
@Service
@RequiredArgsConstructor
public class DocumentRetrievalService {

    private final VectorStore vectorStore;
    private final ChatbotProperties properties;

    public List<Document> retrieve(String question) {
        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
            .vectorStore(vectorStore)
            .topK(properties.rag().topK())
            .similarityThreshold(properties.rag().similarityThreshold())
            .build();
        return retriever.retrieve(new Query(question));
    }
}
