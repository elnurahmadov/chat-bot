package az.ingress.business.service.impl;

import az.ingress.business.dto.FeedbackRequest;
import az.ingress.business.dto.FeedbackResponse;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.mapper.FeedbackMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.FeedbackRepository;
import az.ingress.business.service.FeedbackService;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Feedback;
import az.ingress.core.entity.MessageRole;
import az.ingress.core.exception.FeedbackNotAllowedException;
import az.ingress.core.exception.MessageNotFoundException;
import az.ingress.core.security.EmployeeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FeedbackServiceImpl implements FeedbackService {

    private final ChatMessageRepository chatMessageRepository;
    private final FeedbackRepository feedbackRepository;
    private final FeedbackMapper feedbackMapper;
    private final PiiMasker piiMasker;

    @Transactional
    @Override
    public FeedbackResponse rate(EmployeeContext employee, UUID messageId, FeedbackRequest request) {
        ChatMessage message = chatMessageRepository.findOwn(messageId, employee.username())
            .orElseThrow(() -> new MessageNotFoundException(messageId));
        if (message.getRole() != MessageRole.ASSISTANT) {
            throw new FeedbackNotAllowedException();
        }

        // Flushed before the insert: Hibernate runs inserts before updates, and the unique index allows only one
        // active feedback per answer.
        feedbackRepository.findByChatMessageId(messageId).ifPresent(previous -> {
            previous.markDeleted(employee.username());
            feedbackRepository.saveAndFlush(previous);
        });

        Feedback feedback = new Feedback();
        feedback.setChatMessage(message);
        feedback.setEmployeeUsername(employee.username());
        feedback.setRating(request.rating());
        feedback.setComment(StringUtils.hasText(request.comment()) ? piiMasker.mask(request.comment().strip()) : null);
        feedback = feedbackRepository.saveAndFlush(feedback);
        log.debug("Feedback {} on message {}: {}", feedback.getId(), messageId, feedback.getRating());
        return feedbackMapper.toResponse(feedback);
    }
}
