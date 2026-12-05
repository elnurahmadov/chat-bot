package az.ingress.entrypoint.controller.admin;

import az.ingress.business.dto.DocumentResponse;
import az.ingress.business.ingestion.DocumentIngestionService;
import az.ingress.business.ingestion.DocumentIngestionService.UploadCommand;
import az.ingress.core.security.EmployeeContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Knowledge-base management. TODO: restrict to the KB_ADMIN role once authentication is integrated
 * (decisions.md O1) — until then any caller with the employee header can upload.
 */
@RestController
@RequestMapping("/api/v1/admin/documents")
@RequiredArgsConstructor
@Tag(name = "Admin - Documents", description = "Knowledge-base documents (KB_ADMIN)")
public class DocumentAdminController {

    private final DocumentIngestionService ingestionService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload and index a document (PDF, DOCX, TXT, HTML, ...)",
            description = "Text is extracted, split into chunks, embedded and stored. Identical files are rejected (409).")
    public DocumentResponse upload(
            @Parameter(hidden = true) EmployeeContext admin,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "Title shown in citations; defaults to the file name")
            @RequestParam(required = false) @Size(max = 255) String title,
            @Parameter(description = "Owning department")
            @RequestParam(required = false) @Size(max = 100) String department,
            @Parameter(description = "Access level; defaults to chatbot.ingestion.default-access-level")
            @RequestParam(required = false) @Size(max = 50) String accessLevel,
            @Parameter(description = "Document language: az, ru or en")
            @RequestParam(required = false) @Pattern(regexp = "az|ru|en") String language) {
        return ingestionService.upload(admin, new UploadCommand(file, title, department, accessLevel, language));
    }

    @GetMapping
    @Operation(summary = "List indexed documents, newest first")
    public List<DocumentResponse> list(@Parameter(hidden = true) EmployeeContext admin) {
        return ingestionService.list();
    }
}
