package az.ingress.controller.chat;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationRatingResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CurrentConversationResponse;
import az.ingress.business.dto.RateConversationRequest;
import az.ingress.business.service.ConversationService;
import az.ingress.core.security.CustomerContext;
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

@RestController
@RequestMapping("/api/v1/conversations")
@RequiredArgsConstructor
@Tag(name = "Conversations", description = "The customer's conversation (at most one open at a time)")
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping("/current")
    @Operation(summary = "Open the chat: the current conversation with its messages",
        description = "Returns the open conversation; or the last closed one while it can still be viewed (24 h after closing) "
            + "so the UI can show why it ended (status CLOSED + closeReason); otherwise a new conversation is started.")
    public CurrentConversationResponse current(@Parameter(hidden = true) CustomerContext customer) {
        return conversationService.openCurrent(customer);
    }

    @PostMapping("/new")
    @ResponseStatus(CREATED)
    @Operation(summary = "Start a new conversation (\"Yeni söhbətə başla\")",
        description = "Only when the customer has no open conversation; 409 otherwise.")
    public CurrentConversationResponse startNew(@Parameter(hidden = true) CustomerContext customer) {
        return conversationService.startNew(customer);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the customer's conversation (status for polling)",
        description = "404 for someone else's conversation or a conversation closed more than 24 h ago.")
    public ConversationResponse get(@Parameter(hidden = true) CustomerContext customer, @PathVariable UUID id) {
        return conversationService.get(customer, id);
    }

    @GetMapping("/{id}/messages")
    @Operation(summary = "Get the messages of the customer's conversation, oldest first (incl. operator replies)")
    public List<ChatMessageResponse> getMessages(@Parameter(hidden = true) CustomerContext customer, @PathVariable UUID id) {
        return conversationService.getMessages(customer, id);
    }

    @PostMapping("/{id}/rating")
    @ResponseStatus(CREATED)
    @Operation(summary = "Rate the conversation with the AI (1-5 stars + optional comment); an open one is closed",
        description = "An open AI conversation is closed (RATED). A conversation the customer ended by saying goodbye "
            + "(CLOSED, CUSTOMER_ENDED) can be rated once within closed-view-duration and keeps its close reason. "
            + "409 when the conversation has been handed off to an operator, is closed for another reason, is already "
            + "rated or the view period is over.")
    public ConversationRatingResponse rate(@Parameter(hidden = true) CustomerContext customer, @PathVariable UUID id,
                                           @Valid @RequestBody RateConversationRequest request) {
        return conversationService.rate(customer, id, request);
    }
}
