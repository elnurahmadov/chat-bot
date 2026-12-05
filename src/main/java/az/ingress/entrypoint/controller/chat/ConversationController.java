package az.ingress.entrypoint.controller.chat;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CreateConversationRequest;
import az.ingress.business.service.ConversationService;
import az.ingress.core.security.EmployeeContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1/conversations")
@RequiredArgsConstructor
@Tag(name = "Conversations", description = "Conversation history of the current employee")
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping
    @ResponseStatus(CREATED)
    @Operation(summary = "Create a new conversation")
    public ConversationResponse create(@Parameter(hidden = true) EmployeeContext employee,
                                       @Valid @RequestBody(required = false) CreateConversationRequest request) {
        return conversationService.create(employee, request);
    }

    @GetMapping
    @Operation(summary = "List the current employee's conversations, most recently updated first")
    public List<ConversationResponse> list(@Parameter(hidden = true) EmployeeContext employee) {
        return conversationService.list(employee);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one conversation")
    public ConversationResponse get(@Parameter(hidden = true) EmployeeContext employee, @PathVariable UUID id) {
        return conversationService.get(employee, id);
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "Get the messages of a conversation, oldest first")
    public List<ChatMessageResponse> getMessages(@Parameter(hidden = true) EmployeeContext employee, @PathVariable UUID id) {
        return conversationService.getMessages(employee, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    @Operation(summary = "Delete a conversation (soft delete — hidden from the employee, kept for audit)")
    public void delete(@Parameter(hidden = true) EmployeeContext employee, @PathVariable UUID id) {
        conversationService.delete(employee, id);
    }
}
