package az.ingress.business.ingestion.impl;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.business.ingestion.DocumentIngestionService;
import az.ingress.business.mapper.DocumentMapper;
import az.ingress.business.rag.ChunkMetadata;
import az.ingress.business.repository.DocumentRepository;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.Document;
import az.ingress.core.entity.DocumentStatus;
import az.ingress.core.exception.DocumentWithoutTextException;
import az.ingress.core.exception.DuplicateDocumentException;
import az.ingress.core.exception.ModelUnavailableException;
import az.ingress.core.security.EmployeeContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * ETL for manually uploaded documents: read (Tika) → split (TokenTextSplitter) → enrich metadata → embed + store
 * (VectorStore). The document row and its chunks are written in one transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentIngestionServiceImpl implements DocumentIngestionService {

    private final DocumentRepository documentRepository;
    private final DocumentMapper documentMapper;
    private final VectorStore vectorStore;
    private final ChatbotProperties properties;

    @Transactional
    @Override
    public DocumentResponse upload(EmployeeContext admin, UploadCommand command) {
        byte[] content = readBytes(command.file());
        if (content.length == 0) {
            throw new DocumentWithoutTextException();
        }
        String hash = sha256(content);
        documentRepository.findFirstByContentHash(hash).ifPresent(existing -> {
            throw new DuplicateDocumentException(existing.getId());
        });

        String fileName = StringUtils.hasText(command.file().getOriginalFilename())
                ? StringUtils.getFilename(command.file().getOriginalFilename()) : "unnamed";
        List<org.springframework.ai.document.Document> pages = extractText(content, fileName);

        Document document = new Document();
        document.setTitle(StringUtils.hasText(command.title()) ? command.title().strip() : fileName);
        document.setFileName(fileName);
        document.setContentType(command.file().getContentType());
        document.setContentHash(hash);
        document.setDepartment(blankToNull(command.department()));
        document.setAccessLevel(StringUtils.hasText(command.accessLevel())
                ? command.accessLevel().strip() : properties.ingestion().defaultAccessLevel());
        document.setLanguage(blankToNull(command.language()));
        document.setStatus(DocumentStatus.ACTIVE);
        document.setEmbeddingModel(properties.ingestion().embeddingModelName());
        document.setUploadedBy(admin.username());
        document = documentRepository.saveAndFlush(document);

        List<org.springframework.ai.document.Document> chunks = toChunks(document, pages);
        try {
            vectorStore.add(chunks);
        } catch (RuntimeException ex) {
            throw new ModelUnavailableException(ex);
        }
        document.setChunkCount(chunks.size());
        log.info("Document {} indexed: {} chunks", document.getId(), chunks.size());
        return documentMapper.toResponse(document);
    }

    @Override
    public List<DocumentResponse> list() {
        return documentMapper.toResponses(documentRepository.findAllByOrderByCreatedAtDesc());
    }

    private List<org.springframework.ai.document.Document> extractText(byte[] content, String fileName) {
        ByteArrayResource resource = new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };
        List<org.springframework.ai.document.Document> pages = new TikaDocumentReader(resource).get().stream()
                .filter(page -> StringUtils.hasText(page.getText()))
                .toList();
        if (pages.isEmpty()) {
            throw new DocumentWithoutTextException();
        }
        return pages;
    }

    private List<org.springframework.ai.document.Document> toChunks(Document document,
                                                                   List<org.springframework.ai.document.Document> pages) {
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(properties.ingestion().chunkSize())
                .withChunkOverlap(properties.ingestion().chunkOverlap())
                .build();
        List<org.springframework.ai.document.Document> split = splitter.apply(pages);
        if (split.isEmpty()) {
            throw new DocumentWithoutTextException();
        }
        return IntStream.range(0, split.size())
                .mapToObj(i -> new org.springframework.ai.document.Document(split.get(i).getText(), metadata(document, i)))
                .toList();
    }

    /** Only our own keys (no reader-specific metadata); null values are not allowed by Spring AI. */
    private static Map<String, Object> metadata(Document document, int chunkIndex) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(ChunkMetadata.DOCUMENT_ID, document.getId().toString());
        metadata.put(ChunkMetadata.TITLE, document.getTitle());
        metadata.put(ChunkMetadata.FILE_NAME, document.getFileName());
        metadata.put(ChunkMetadata.ACCESS_LEVEL, document.getAccessLevel());
        metadata.put(ChunkMetadata.EMBEDDING_MODEL, document.getEmbeddingModel());
        metadata.put(ChunkMetadata.CHUNK_INDEX, chunkIndex);
        if (document.getDepartment() != null) {
            metadata.put(ChunkMetadata.DEPARTMENT, document.getDepartment());
        }
        if (document.getLanguage() != null) {
            metadata.put(ChunkMetadata.LANGUAGE, document.getLanguage());
        }
        return metadata;
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
