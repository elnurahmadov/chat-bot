package az.ingress.business.ingestion;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.core.security.EmployeeContext;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Knowledge-base documents: upload and index, list.
 */
public interface DocumentIngestionService {

    /**
     * Extracts the text, splits it into chunks, embeds and stores them. Identical files are rejected.
     */
    DocumentResponse upload(EmployeeContext admin, UploadCommand command);

    /**
     * Indexed documents, newest first.
     */
    List<DocumentResponse> list();

    record UploadCommand(MultipartFile file, String title, String department, String accessLevel, String language) {
    }
}
