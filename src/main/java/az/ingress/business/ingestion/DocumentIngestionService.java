package az.ingress.business.ingestion;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.core.security.AdminContext;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Knowledge-base documents: upload and index, new versions, removal, list, download of the original file.
 * <p>
 * Old versions and removed documents are soft-deleted; their chunks are physically removed from
 * {@code vector_store}, which is an index rebuildable from the documents, not a business record.
 */
public interface DocumentIngestionService {

    /**
     * Extracts the text, splits it into chunks, embeds and stores them; the original file is stored too. Identical files
     * are rejected.
     */
    DocumentResponse upload(AdminContext admin, UploadCommand command);

    /**
     * Indexes a new version of an active document and retires the old one in the same transaction: the old row is
     * soft-deleted with status {@code SUPERSEDED} and its chunks are removed from the index. Metadata not given in
     * the command (title, department, access level, language) is taken over from the old version.
     */
    DocumentResponse uploadNewVersion(AdminContext admin, UUID documentId, UploadCommand command);

    /**
     * Removes an active document from answers: the row is soft-deleted with status {@code REMOVED} and its chunks are
     * removed from the index.
     */
    void remove(AdminContext admin, UUID documentId);

    /**
     * Active documents, newest first.
     */
    List<DocumentResponse> list();

    /**
     * The original uploaded file of an active document. Throws {@code DocumentNotFoundException} if the document is not
     * active and {@code DocumentFileNotFoundException} if it was uploaded before original files were stored.
     */
    DocumentFileContent file(UUID documentId);

    record DocumentFileContent(String fileName, String contentType, byte[] content) {
    }

    record UploadCommand(MultipartFile file, String title, String department, String accessLevel, String language) {
    }
}
