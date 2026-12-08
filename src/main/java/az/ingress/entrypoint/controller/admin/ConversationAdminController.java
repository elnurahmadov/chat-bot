package az.ingress.entrypoint.controller.admin;

import az.ingress.business.dto.AdminConversationResponse;
import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.service.AdminConversationService;
import az.ingress.core.security.AdminContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * TODO: restrict to the admin role once authentication is integrated (decisions.md O1).
 */
@RestController
@RequestMapping("/api/v1/admin/conversations")
@RequiredArgsConstructor
@Tag(name = "Admin - Chat history", description = "How the AI and the operators answered")
public class ConversationAdminController {

    private final AdminConversationService adminService;

    @GetMapping
    @Operation(summary = "All conversations, newest first (soft-deleted ones included)")
    public PagedModel<AdminConversationResponse> list(@Parameter(hidden = true) AdminContext admin,
                                                      @Parameter(description = "Page number, from 0")
                                                      @RequestParam(defaultValue = "0") @Min(0) int page,
                                                      @Parameter(description = "Page size, 1-100")
                                                      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(adminService.list(admin, PageRequest.of(page, size)));
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "Messages of a conversation, oldest first, with sources and operator names")
    public List<MessageDetailResponse> getMessages(@Parameter(hidden = true) AdminContext admin, @PathVariable UUID id) {
        return adminService.getMessages(admin, id);
    }
}
