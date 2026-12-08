package az.ingress.entrypoint.controller.operator;

import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.dto.OperatorConversationResponse;
import az.ingress.business.dto.OperatorReplyRequest;
import az.ingress.business.service.OperatorConversationService;
import az.ingress.core.security.OperatorContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

/**
 * TODO: restrict to the operator role once authentication is integrated (decisions.md O1).
 */
@RestController
@RequestMapping("/api/v1/operator/conversations")
@RequiredArgsConstructor
@Tag(name = "Operator - Conversations", description = "Conversations the AI could not answer")
public class OperatorConversationController {

    private final OperatorConversationService operatorService;

    @GetMapping("/waiting")
    @Operation(summary = "\"Gözləyənlər\": conversations nobody has taken yet, oldest handoff first")
    public List<OperatorConversationResponse> waiting(@Parameter(hidden = true) OperatorContext operator) {
        return operatorService.listWaiting(operator);
    }

    @GetMapping("/mine")
    @Operation(summary = "\"Söhbətlərim\": conversations taken by the current operator")
    public List<OperatorConversationResponse> mine(@Parameter(hidden = true) OperatorContext operator) {
        return operatorService.listMine(operator);
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "The whole conversation (AI part included) with sources",
        description = "For a waiting conversation or one taken by the current operator; 404 otherwise.")
    public List<MessageDetailResponse> getMessages(@Parameter(hidden = true) OperatorContext operator, @PathVariable UUID id) {
        return operatorService.getMessages(operator, id);
    }

    @PostMapping("/{id}/take")
    @Operation(summary = "Take a waiting conversation",
        description = "Only the first operator succeeds; 409 (error.conversation.already-taken) if another operator was first.")
    public OperatorConversationResponse take(@Parameter(hidden = true) OperatorContext operator, @PathVariable UUID id) {
        return operatorService.take(operator, id);
    }

    @PostMapping("/{id}/release")
    @Operation(summary = "Put an own conversation back into the queue")
    public OperatorConversationResponse release(@Parameter(hidden = true) OperatorContext operator, @PathVariable UUID id) {
        return operatorService.release(operator, id);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(CREATED)
    @Operation(summary = "Reply to the customer", description = "The conversation stays open. 409 if it has been closed.")
    public MessageDetailResponse reply(@Parameter(hidden = true) OperatorContext operator, @PathVariable UUID id,
                                       @Valid @RequestBody OperatorReplyRequest request) {
        return operatorService.reply(operator, id, request);
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Close an own conversation")
    public OperatorConversationResponse close(@Parameter(hidden = true) OperatorContext operator, @PathVariable UUID id) {
        return operatorService.close(operator, id);
    }
}
