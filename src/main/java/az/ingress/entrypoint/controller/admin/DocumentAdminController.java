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
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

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

    @PostMapping(consumes = MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(CREATED)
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

    @PostMapping(path = "/{id}/versions", consumes = MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(CREATED)
    @Operation(summary = "Upload a new version of a document",
        description = "The new file is indexed and replaces the old version in answers: the old version is soft-deleted "
            + "(status SUPERSEDED) and its chunks are removed from the index. Parameters that are not given are taken over "
            + "from the old version. Returns 404 if the document is not active, 409 if the file is identical to an "
            + "active document.")
    public DocumentResponse uploadNewVersion(
        @Parameter(hidden = true) EmployeeContext admin,
        @Parameter(description = "Id of the active document to replace") @PathVariable UUID id,
        @RequestPart("file") MultipartFile file,
        @Parameter(description = "Title shown in citations; defaults to the old version's title")
        @RequestParam(required = false) @Size(max = 255) String title,
        @Parameter(description = "Owning department; defaults to the old version's department")
        @RequestParam(required = false) @Size(max = 100) String department,
        @Parameter(description = "Access level; defaults to the old version's access level")
        @RequestParam(required = false) @Size(max = 50) String accessLevel,
        @Parameter(description = "Document language: az, ru or en; defaults to the old version's language")
        @RequestParam(required = false) @Pattern(regexp = "az|ru|en") String language) {
        return ingestionService.uploadNewVersion(admin, id, new UploadCommand(file, title, department, accessLevel, language));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    @Operation(summary = "Remove a document from answers",
        description = "Soft delete: the document row is kept (status REMOVED), its chunks are removed from the index. "
            + "Returns 404 if the document is not active.")
    public void remove(@Parameter(hidden = true) EmployeeContext admin,
                       @Parameter(description = "Id of the active document") @PathVariable UUID id) {
        ingestionService.remove(admin, id);
    }

    @GetMapping
    @Operation(summary = "List active documents, newest first")
    public List<DocumentResponse> list(@Parameter(hidden = true) EmployeeContext admin) {
        return ingestionService.list();
    }
}
