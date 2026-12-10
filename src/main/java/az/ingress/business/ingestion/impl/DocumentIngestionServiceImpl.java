package az.ingress.business.ingestion.impl;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.business.ingestion.DocumentIngestionService;
import az.ingress.business.mapper.DocumentMapper;
import az.ingress.business.repository.DocumentFileRepository;
import az.ingress.business.repository.DocumentRepository;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.Document;
import az.ingress.core.entity.DocumentFile;
import az.ingress.core.enums.DocumentStatus;
import az.ingress.core.exception.DocumentFileNotFoundException;
import az.ingress.core.exception.DocumentNotFoundException;
import az.ingress.core.exception.DocumentWithoutTextException;
import az.ingress.core.exception.DuplicateDocumentException;
import az.ingress.core.exception.ModelUnavailableException;
import az.ingress.core.security.AdminContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static az.ingress.business.rag.ChunkMetadata.ACCESS_LEVEL;
import static az.ingress.business.rag.ChunkMetadata.CHUNK_INDEX;
import static az.ingress.business.rag.ChunkMetadata.DEPARTMENT;
import static az.ingress.business.rag.ChunkMetadata.DOCUMENT_ID;
import static az.ingress.business.rag.ChunkMetadata.EMBEDDING_MODEL;
import static az.ingress.business.rag.ChunkMetadata.FILE_NAME;
import static az.ingress.business.rag.ChunkMetadata.LANGUAGE;
import static az.ingress.business.rag.ChunkMetadata.TITLE;
import static az.ingress.core.enums.DocumentStatus.ACTIVE;
import static az.ingress.core.enums.DocumentStatus.REMOVED;
import static az.ingress.core.enums.DocumentStatus.SUPERSEDED;

/**
 * ETL for manually uploaded documents: read (Tika) → split (TokenTextSplitter) → enrich metadata → embed + store
 * (VectorStore). The original file is stored in {@code document_file} so that admins can download it.
 * The document row, its file and its chunks are written in one transaction; so are a new version and the
 * retirement of the old one (VectorStore uses JdbcTemplate on the same DataSource and joins the JPA transaction).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentIngestionServiceImpl implements DocumentIngestionService {

    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentMapper documentMapper;
    private final VectorStore vectorStore;
    private final ChatbotProperties properties;

    /**
     * Only our own keys (no reader-specific metadata); null values are not allowed by Spring AI.
     */
    private static Map<String, Object> metadata(Document document, int chunkIndex) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put(DOCUMENT_ID, document.getId().toString());
        metadata.put(TITLE, document.getTitle());
        metadata.put(FILE_NAME, document.getFileName());
        metadata.put(ACCESS_LEVEL, document.getAccessLevel());
        metadata.put(EMBEDDING_MODEL, document.getEmbeddingModel());
        metadata.put(CHUNK_INDEX, chunkIndex);
        if (document.getDepartment() != null) {
            metadata.put(DEPARTMENT, document.getDepartment());
        }
        if (document.getLanguage() != null) {
            metadata.put(LANGUAGE, document.getLanguage());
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

    private static String firstText(String value, String fallback) {
        return StringUtils.hasText(value) ? value.strip() : fallback;
    }

    @Transactional
    @Override
    public DocumentResponse upload(AdminContext admin, UploadCommand command) {
        Document document = index(admin, command, null);
        return documentMapper.toResponse(document, true);
    }

    @Transactional
    @Override
    public DocumentResponse uploadNewVersion(AdminContext admin, UUID documentId, UploadCommand command) {
        Document previous = documentRepository.findById(documentId)
            .orElseThrow(() -> new DocumentNotFoundException(documentId));
        // New chunks are added before the old ones are removed; both happen in this transaction, so answers never see
        // a moment without the document, and a failure (e.g. the embedding model is down) keeps the old version.
        Document document = index(admin, command, previous);
        retire(admin, previous, SUPERSEDED);
        log.info("Document {} superseded by {} (version {})", previous.getId(), document.getId(), document.getVersion());
        return documentMapper.toResponse(document, true);
    }

    @Transactional
    @Override
    public void remove(AdminContext admin, UUID documentId) {
        Document document = documentRepository.findById(documentId)
            .orElseThrow(() -> new DocumentNotFoundException(documentId));
        retire(admin, document, REMOVED);
        log.info("Document {} removed by {}", document.getId(), admin.username());
    }

    @Override
    public List<DocumentResponse> list() {
        List<Document> documents = documentRepository.findAllByOrderByCreatedAtDesc();
        if (documents.isEmpty()) {
            return List.of();
        }
        Set<UUID> withFile = documentFileRepository.findDocumentIdsWithFile(documents.stream().map(Document::getId).toList());
        return documents.stream()
            .map(document -> documentMapper.toResponse(document, withFile.contains(document.getId())))
            .toList();
    }

    @Override
    public DocumentFileContent file(UUID documentId) {
        Document document = documentRepository.findById(documentId)
            .orElseThrow(() -> new DocumentNotFoundException(documentId));
        DocumentFile file = documentFileRepository.findByDocumentId(documentId)
            .orElseThrow(() -> new DocumentFileNotFoundException(documentId));
        return new DocumentFileContent(document.getFileName(), document.getContentType(), file.getContent());
    }

    /**
     * Stores a new document row (a new version of {@code previous} if given) and indexes its chunks.
     */
    private Document index(AdminContext admin, UploadCommand command, Document previous) {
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
        document.setFileName(fileName);
        document.setContentType(command.file().getContentType());
        document.setContentHash(hash);
        if (previous == null) {
            document.setTitle(firstText(command.title(), fileName));
            document.setDepartment(blankToNull(command.department()));
            document.setAccessLevel(firstText(command.accessLevel(), properties.ingestion().defaultAccessLevel()));
            document.setLanguage(blankToNull(command.language()));
        } else {
            document.setTitle(firstText(command.title(), previous.getTitle()));
            document.setDepartment(firstText(command.department(), previous.getDepartment()));
            document.setAccessLevel(firstText(command.accessLevel(), previous.getAccessLevel()));
            document.setLanguage(firstText(command.language(), previous.getLanguage()));
            document.setVersion(previous.getVersion() + 1);
            document.setPreviousVersionId(previous.getId());
        }
        document.setStatus(ACTIVE);
        document.setEmbeddingModel(properties.ingestion().embeddingModelName());
        document.setUploadedBy(admin.username());
        document = documentRepository.saveAndFlush(document);

        DocumentFile file = new DocumentFile();
        file.setDocumentId(document.getId());
        file.setContent(content);
        file.setSizeBytes(content.length);
        documentFileRepository.save(file);

        List<org.springframework.ai.document.Document> chunks = toChunks(document, pages);
        try {
            vectorStore.add(chunks);
        } catch (RuntimeException ex) {
            throw new ModelUnavailableException(ex);
        }
        document.setChunkCount(chunks.size());
        log.info("Document {} indexed: {} chunks", document.getId(), chunks.size());
        return document;
    }

    /**
     * Takes a document out of answers: soft-deletes the row and removes its chunks from the index.
     * The chunks are derived data; audit keeps the cited chunk text in {@code chat_message_source}.
     */
    private void retire(AdminContext admin, Document document, DocumentStatus status) {
        vectorStore.delete(new FilterExpressionBuilder()
            .eq(DOCUMENT_ID, document.getId().toString())
            .build());
        document.setStatus(status);
        document.markDeleted(admin.username());
        documentRepository.saveAndFlush(document);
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
}
