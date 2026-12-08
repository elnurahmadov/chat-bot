package az.ingress.entrypoint.controller.feedback;

import az.ingress.business.dto.FeedbackRequest;
import az.ingress.business.dto.FeedbackResponse;
import az.ingress.business.service.FeedbackService;
import az.ingress.core.security.CustomerContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
@Tag(name = "Feedback", description = "\"Was my answer helpful? Yes / No\" on AI answers")
public class FeedbackController {

    private final FeedbackService feedbackService;

    @PostMapping("/{id}/feedback")
    @ResponseStatus(CREATED)
    @Operation(summary = "Rate an AI answer: UP = \"Yes\", DOWN = \"No\" (+ optional comment)",
        description = "Only AI answers in the customer's own conversation can be rated, and only while the conversation is "
            + "with the AI. Rating again replaces the previous feedback (the old one is kept as history). Returns 404 for an "
            + "unknown or someone else's message, 400 for a question, 409 after the handoff to an operator or when the "
            + "conversation is closed.")
    public FeedbackResponse rate(@Parameter(hidden = true) CustomerContext customer,
                                 @Parameter(description = "Answer message id (messageId from the chat response)")
                                 @PathVariable UUID id,
                                 @Valid @RequestBody FeedbackRequest request) {
        return feedbackService.rate(customer, id, request);
    }
}
