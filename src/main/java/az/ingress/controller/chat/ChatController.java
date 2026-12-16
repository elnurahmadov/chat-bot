package az.ingress.controller.chat;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.business.service.ChatService;
import az.ingress.core.security.CustomerContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "Customers' questions: AI answers or handoff to an operator")
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    @Operation(summary = "Ask a question in the customer's open conversation",
        description = "The AI answers from the bank's public documents. If it cannot answer a question about the bank, the "
            + "conversation is handed off to the operators (conversationStatus WAITING_OPERATOR, role SYSTEM notice); after "
            + "that questions are only stored for the operator (messageId null). When the customer says goodbye the "
            + "conversation is closed (CLOSED, CUSTOMER_ENDED) and ratingRequested is true. Returns 409 when the conversation is closed. "
            + "Answer time depends on the model server (can be minutes on CPU). Use Accept-Language (az, ru, en) for fixed texts.")
    public ChatAnswerResponse ask(@Parameter(hidden = true) CustomerContext customer,
                                  @Valid @RequestBody ChatQuestionRequest request) {
        return chatService.ask(customer, request);
    }
}
