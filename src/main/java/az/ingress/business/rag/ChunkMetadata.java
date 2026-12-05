package az.ingress.business.rag;

/**
 * Metadata keys stored with every chunk in {@code vector_store}.
 */
public final class ChunkMetadata {

    public static final String DOCUMENT_ID = "documentId";
    public static final String TITLE = "title";
    public static final String FILE_NAME = "fileName";
    public static final String DEPARTMENT = "department";
    public static final String ACCESS_LEVEL = "accessLevel";
    public static final String LANGUAGE = "language";
    public static final String EMBEDDING_MODEL = "embeddingModel";
    public static final String CHUNK_INDEX = "chunkIndex";

    private ChunkMetadata() {
    }
}
