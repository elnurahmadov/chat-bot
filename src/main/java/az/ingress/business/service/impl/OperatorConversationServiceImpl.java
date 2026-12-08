package az.ingress.business.service.impl;

import az.ingress.business.dto.MessageDetailResponse;
import az.ingress.business.dto.OperatorConversationResponse;
import az.ingress.business.dto.OperatorReplyRequest;
import az.ingress.business.mapper.ConversationMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationRepository;
import az.ingress.business.service.OperatorConversationService;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.CloseReason;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationStatus;
import az.ingress.core.entity.MessageRole;
import az.ingress.core.exception.ConversationAlreadyTakenException;
import az.ingress.core.exception.ConversationClosedException;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.security.OperatorContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Operators' actions lock the conversation row: of two operators taking the same conversation at the same time the
 * second one waits for the first and then gets 409.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OperatorConversationServiceImpl implements OperatorConversationService {

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationMapper conversationMapper;
    private final ConversationLifecycle lifecycle;

    private static boolean isOwn(OperatorContext operator, Conversation conversation) {
        return operator.username().equals(conversation.getOperatorUsername());
    }

    @Override
    public List<OperatorConversationResponse> listWaiting(OperatorContext operator) {
        return conversationMapper.toOperatorResponses(
            conversationRepository.findAllByStatusOrderByHandedOffAtAsc(ConversationStatus.WAITING_OPERATOR));
    }

    @Transactional
    @Override
    public List<OperatorConversationResponse> listMine(OperatorContext operator) {
        List<Conversation> mine = conversationRepository
            .findAllByStatusAndOperatorUsernameOrderByHandedOffAtAsc(ConversationStatus.WITH_OPERATOR, operator.username());
        return conversationMapper.toOperatorResponses(mine.stream()
            .filter(conversation -> !lifecycle.closeIfTimedOut(conversation))
            .toList());
    }

    @Transactional
    @Override
    public List<MessageDetailResponse> getMessages(OperatorContext operator, UUID id) {
        Conversation conversation = conversationRepository.findWithLockById(id)
            .orElseThrow(() -> new ConversationNotFoundException(id));
        lifecycle.closeIfTimedOut(conversation);
        boolean visible = conversation.getStatus() == ConversationStatus.WAITING_OPERATOR
            || conversation.getStatus() == ConversationStatus.WITH_OPERATOR && isOwn(operator, conversation);
        if (!visible) {
            throw new ConversationNotFoundException(id);
        }
        return conversationMapper.toDetailResponses(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(id));
    }

    @Transactional
    @Override
    public OperatorConversationResponse take(OperatorContext operator, UUID id) {
        Conversation conversation = conversationRepository.findWithLockById(id)
            .orElseThrow(() -> new ConversationNotFoundException(id));
        switch (conversation.getStatus()) {
            case WAITING_OPERATOR -> {
                conversation.setStatus(ConversationStatus.WITH_OPERATOR);
                conversation.setOperatorUsername(operator.username());
                log.info("Conversation {} taken by operator {}", id, operator.username());
            }
            case WITH_OPERATOR -> {
                if (!isOwn(operator, conversation)) {
                    throw new ConversationAlreadyTakenException(id);
                }
            }
            default -> throw new ConversationNotFoundException(id);
        }
        return conversationMapper.toOperatorResponse(conversation);
    }

    @Transactional
    @Override
    public OperatorConversationResponse release(OperatorContext operator, UUID id) {
        Conversation conversation = ownOpen(operator, id);
        conversation.setStatus(ConversationStatus.WAITING_OPERATOR);
        conversation.setOperatorUsername(null);
        // The customer-inactivity timeout counts from a reply of the operator who has the conversation
        conversation.setLastOperatorReplyAt(null);
        log.info("Conversation {} put back into the queue by operator {}", id, operator.username());
        return conversationMapper.toOperatorResponse(conversation);
    }

    @Transactional(noRollbackFor = ConversationClosedException.class)
    @Override
    public MessageDetailResponse reply(OperatorContext operator, UUID id, OperatorReplyRequest request) {
        Conversation conversation = ownOpen(operator, id);
        conversation.setLastOperatorReplyAt(lifecycle.now());

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(MessageRole.OPERATOR);
        message.setOperatorUsername(operator.username());
        message.setContent(request.content().strip());
        message = chatMessageRepository.saveAndFlush(message);
        log.debug("Operator {} replied in conversation {}", operator.username(), id);
        return conversationMapper.toDetailResponse(message);
    }

    @Transactional(noRollbackFor = ConversationClosedException.class)
    @Override
    public OperatorConversationResponse close(OperatorContext operator, UUID id) {
        Conversation conversation = ownOpen(operator, id);
        conversation.close(CloseReason.OPERATOR_CLOSED, lifecycle.now(), operator.username());
        log.info("Conversation {} closed by operator {}", id, operator.username());
        return conversationMapper.toOperatorResponse(conversation);
    }

    /**
     * The operator's own conversation that is still open (time rules applied); 404 for a conversation of someone else,
     * 409 if the own conversation has been closed.
     */
    private Conversation ownOpen(OperatorContext operator, UUID id) {
        Conversation conversation = conversationRepository.findWithLockById(id)
            .filter(c -> isOwn(operator, c))
            .orElseThrow(() -> new ConversationNotFoundException(id));
        lifecycle.closeIfTimedOut(conversation);
        if (conversation.isClosed()) {
            throw new ConversationClosedException(id);
        }
        if (conversation.getStatus() != ConversationStatus.WITH_OPERATOR) {
            throw new ConversationNotFoundException(id);
        }
        return conversation;
    }
}
