package az.ingress.entrypoint.controller.chat;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.business.service.ChatService;
import az.ingress.core.security.EmployeeContext;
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
@Tag(name = "Chat", description = "Ask questions about the bank's internal documents")
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    @Operation(summary = "Ask a question and get a grounded answer with sources",
            description = "Without conversationId a new conversation is started. Answer time depends on the model server "
                    + "(can be minutes on CPU). Use Accept-Language (az, ru, en) for fixed texts such as the disclaimer.")
    public ChatAnswerResponse ask(@Parameter(hidden = true) EmployeeContext employee,
                                  @Valid @RequestBody ChatQuestionRequest request) {
        return chatService.ask(employee, request);
    }
}
