package az.ingress.business.rag;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.security.CustomerContext;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the chunks relevant to a question. ALWAYS applies the customer's access filter — never bypass it.
 */
@Service
@RequiredArgsConstructor
public class DocumentRetrievalService {

    private final VectorStore vectorStore;
    private final ChatbotProperties properties;

    public List<Document> retrieve(CustomerContext customer, String question) {
        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
            .vectorStore(vectorStore)
            .topK(properties.rag().topK())
            .similarityThreshold(properties.rag().similarityThreshold())
            .filterExpression(accessFilter(customer))
            .build();
        return retriever.retrieve(new Query(question));
    }

    /**
     * Chunks customers may read: only documents with the customer access levels ({@code chatbot.access.customer-access-levels},
     * PUBLIC). Internal documents are never used for customers' answers.
     */
    Filter.Expression accessFilter(CustomerContext customer) {
        List<Object> levels = new ArrayList<>(properties.access().customerAccessLevels());
        return new FilterExpressionBuilder().in(ChunkMetadata.ACCESS_LEVEL, levels).build();
    }
}
