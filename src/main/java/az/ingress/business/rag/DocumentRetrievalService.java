package az.ingress.business.rag;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.security.EmployeeContext;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

/**
 * Finds the chunks relevant to a question. ALWAYS applies the employee's access filter — never bypass it.
 */
@Service
@RequiredArgsConstructor
public class DocumentRetrievalService {

    private final VectorStore vectorStore;
    private final ChatbotProperties properties;

    public List<Document> retrieve(EmployeeContext employee, String question) {
        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .topK(properties.rag().topK())
                .similarityThreshold(properties.rag().similarityThreshold())
                .filterExpression(accessFilter(employee))
                .build();
        return retriever.retrieve(new Query(question));
    }

    /**
     * Chunks the employee may read. TEMPORARY: every employee gets the configured default access levels until the
     * access model is decided (decisions.md O2); then levels / department come from {@link EmployeeContext}.
     */
    Filter.Expression accessFilter(EmployeeContext employee) {
        List<Object> levels = new ArrayList<>(properties.access().defaultEmployeeAccessLevels());
        return new FilterExpressionBuilder().in(ChunkMetadata.ACCESS_LEVEL, levels).build();
    }
}
