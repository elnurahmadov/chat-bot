package az.ingress.business.service.impl;

import az.ingress.business.dto.FeedbackRequest;
import az.ingress.business.dto.FeedbackResponse;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.mapper.FeedbackMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.FeedbackRepository;
import az.ingress.business.service.FeedbackService;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.Feedback;
import az.ingress.core.exception.ConversationClosedException;
import az.ingress.core.exception.FeedbackNotAllowedException;
import az.ingress.core.exception.MessageNotFoundException;
import az.ingress.core.exception.NotAiConversationException;
import az.ingress.core.security.CustomerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.UUID;

import static az.ingress.core.enums.MessageRole.ASSISTANT;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackServiceImpl implements FeedbackService {

    private final ChatMessageRepository chatMessageRepository;
    private final FeedbackRepository feedbackRepository;
    private final FeedbackMapper feedbackMapper;
    private final PiiMasker piiMasker;
    private final ConversationLifecycle lifecycle;

    @Transactional
    @Override
    public FeedbackResponse rate(CustomerContext customer, UUID messageId, FeedbackRequest request) {
        ChatMessage message = chatMessageRepository.findOwn(messageId, customer.customerId())
            .orElseThrow(() -> new MessageNotFoundException(messageId));
        if (message.getRole() != ASSISTANT) {
            throw new FeedbackNotAllowedException();
        }
        // "Was my answer helpful?" belongs to the conversation with the AI only
        Conversation conversation = message.getConversation();
        if (conversation.isWithOperators()) {
            throw new NotAiConversationException();
        }
        if (lifecycle.isAiSessionOver(conversation)) {
            throw new ConversationClosedException(conversation.getId());
        }

        // Flushed before the insert: Hibernate runs inserts before updates, and the unique index allows only one
        // active feedback per answer.
        feedbackRepository.findByChatMessageId(messageId).ifPresent(previous -> {
            previous.markDeleted(customer.customerId());
            feedbackRepository.saveAndFlush(previous);
        });

        Feedback feedback = new Feedback();
        feedback.setChatMessage(message);
        feedback.setEmployeeUsername(customer.customerId());
        feedback.setRating(request.rating());
        feedback.setComment(StringUtils.hasText(request.comment()) ? piiMasker.mask(request.comment().strip()) : null);
        feedback = feedbackRepository.saveAndFlush(feedback);
        log.debug("Feedback {} on message {}: {}", feedback.getId(), messageId, feedback.getRating());
        return feedbackMapper.toResponse(feedback);
    }
}
