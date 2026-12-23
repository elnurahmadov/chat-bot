package az.ingress.business.service.impl;

import az.ingress.business.dto.ChatMessageResponse;
import az.ingress.business.dto.ConversationRatingResponse;
import az.ingress.business.dto.ConversationResponse;
import az.ingress.business.dto.CurrentConversationResponse;
import az.ingress.business.dto.RateConversationRequest;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.mapper.ConversationMapper;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationRatingRepository;
import az.ingress.business.repository.ConversationRepository;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatTurn;
import az.ingress.business.service.ConversationService;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationRating;
import az.ingress.core.enums.MessageRole;
import az.ingress.core.exception.ConversationClosedException;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.exception.NotAiConversationException;
import az.ingress.core.exception.OpenConversationExistsException;
import az.ingress.core.security.CustomerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static az.ingress.core.enums.CloseReason.CUSTOMER_ENDED;
import static az.ingress.core.enums.CloseReason.RATED;
import static az.ingress.core.enums.ConversationStatus.AI_ACTIVE;
import static az.ingress.core.enums.ConversationStatus.WAITING_OPERATOR;
import static az.ingress.core.enums.MessageRole.ASSISTANT;
import static az.ingress.core.enums.MessageRole.SYSTEM;
import static az.ingress.core.enums.MessageRole.USER;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

/**
 * Conversations of the current customer. Every status change locks the conversation row, so parallel questions,
 * the handoff and operators' actions on one conversation are serialized.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConversationServiceImpl implements ConversationService {

    private static final int TITLE_MAX_LENGTH = 80;
    private static final List<MessageRole> HISTORY_ROLES = List.of(USER, ASSISTANT);

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationRatingRepository ratingRepository;
    private final ConversationMapper conversationMapper;
    private final ChatbotProperties properties;
    private final ConversationLifecycle lifecycle;
    private final PiiMasker piiMasker;
    private final TransactionTemplate transactionTemplate;

    private static String toTitle(String question) {
        String singleLine = question.replaceAll("\\s+", " ").strip();
        return singleLine.length() <= TITLE_MAX_LENGTH ? singleLine : singleLine.substring(0, TITLE_MAX_LENGTH - 1) + "…";
    }

    private static ChatMessage message(Conversation conversation, MessageRole role, AnswerRecord answer) {
        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(role);
        message.setContent(answer.content());
        message.setModelName(answer.modelName());
        message.setPromptTokens(answer.promptTokens());
        message.setCompletionTokens(answer.completionTokens());
        message.setLatencyMs(answer.latencyMs());
        message.setSources(new ArrayList<>(answer.sources()));
        message.setUnansweredQuestionId(answer.unansweredQuestionId());
        return message;
    }

    private static void ensureOpen(Conversation conversation) {
        if (conversation.isClosed()) {
            throw new ConversationClosedException(conversation.getId());
        }
    }

    @Transactional(propagation = NOT_SUPPORTED)
    @Override
    public CurrentConversationResponse openCurrent(CustomerContext customer) {
        return inTransactionWithRetry(() -> {
            Conversation latest = latestLocked(customer);
            Conversation conversation = latest != null && lifecycle.isVisibleToCustomer(latest) ? latest : create(customer);
            return current(conversation);
        });
    }

    @Transactional(propagation = NOT_SUPPORTED)
    @Override
    public CurrentConversationResponse startNew(CustomerContext customer) {
        return inTransactionWithRetry(() -> {
            Conversation latest = latestLocked(customer);
            if (latest != null && !latest.isClosed()) {
                throw new OpenConversationExistsException();
            }
            return current(create(customer));
        });
    }

    @Transactional
    @Override
    public ConversationResponse get(CustomerContext customer, UUID id) {
        return conversationMapper.toResponse(findVisible(customer, id));
    }

    @Transactional
    @Override
    public List<ChatMessageResponse> getMessages(CustomerContext customer, UUID id) {
        Conversation conversation = findVisible(customer, id);
        return conversationMapper.toMessageResponses(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(conversation.getId()));
    }

    @Transactional(noRollbackFor = ConversationClosedException.class)
    @Override
    public ConversationRatingResponse rate(CustomerContext customer, UUID id, RateConversationRequest request) {
        Conversation conversation = findOwnLocked(customer, id);
        boolean endedByCustomer = conversation.getCloseReason() == CUSTOMER_ENDED;
        if (endedByCustomer) {
            // Said goodbye: rated once, while the customer can still view the conversation
            if (!lifecycle.isVisibleToCustomer(conversation) || ratingRepository.existsByConversationId(conversation.getId())) {
                throw new ConversationClosedException(conversation.getId());
            }
        } else {
            ensureOpen(conversation);
            if (conversation.getStatus() != AI_ACTIVE) {
                throw new NotAiConversationException();
            }
        }

        ConversationRating rating = new ConversationRating();
        rating.setConversation(conversation);
        rating.setCustomerId(customer.customerId());
        rating.setStars(request.stars().shortValue());
        rating.setComment(StringUtils.hasText(request.comment()) ? piiMasker.mask(request.comment().strip()) : null);
        rating = ratingRepository.saveAndFlush(rating);

        if (!endedByCustomer) {
            conversation.close(RATED, lifecycle.now(), customer.customerId());
        }
        log.debug("Conversation {} rated with {} stars", id, request.stars());
        return conversationMapper.toRatingResponse(rating);
    }

    /**
     * Short transaction — the LLM is called outside it. Closing for a time rule is kept although the method then fails.
     */
    @Transactional(noRollbackFor = ConversationClosedException.class)
    @Override
    public ChatTurn startTurn(CustomerContext customer, UUID conversationId, String maskedQuestion) {
        Conversation conversation = findOwnLocked(customer, conversationId);
        ensureOpen(conversation);

        List<ChatTurn.HistoryMessage> history = conversation.getStatus() == AI_ACTIVE
            ? loadHistory(conversation.getId())
            : List.of();

        if (conversation.getTitle() == null) {
            conversation.setTitle(toTitle(maskedQuestion));
        }
        conversation.setLastCustomerMessageAt(lifecycle.now());

        ChatMessage question = new ChatMessage();
        question.setConversation(conversation);
        question.setRole(USER);
        question.setContent(maskedQuestion);
        question = chatMessageRepository.save(question);

        return new ChatTurn(conversation.getId(), question.getId(), conversation.getStatus(), history);
    }

    @Transactional
    @Override
    public ChatMessage saveAnswer(UUID conversationId, AnswerRecord answer) {
        Conversation conversation = lockedById(conversationId);
        conversation.setUpdatedAt(Instant.now());
        return chatMessageRepository.saveAndFlush(message(conversation, ASSISTANT, answer));
    }

    @Transactional
    @Override
    public ChatMessage saveAnswerAndEnd(UUID conversationId, String customerId, AnswerRecord answer) {
        Conversation conversation = lockedById(conversationId);
        lifecycle.closeIfTimedOut(conversation);
        if (conversation.getStatus() == AI_ACTIVE) {
            conversation.close(CUSTOMER_ENDED, lifecycle.now(), customerId);
            log.info("Conversation {} ended by the customer", conversationId);
        }
        conversation.setUpdatedAt(Instant.now());
        return chatMessageRepository.saveAndFlush(message(conversation, ASSISTANT, answer));
    }

    @Transactional
    @Override
    public Optional<ChatMessage> handOff(UUID conversationId, AnswerRecord notice) {
        Conversation conversation = lockedById(conversationId);
        if (conversation.isClosed()) {
            return Optional.empty();
        }
        if (conversation.getStatus() == AI_ACTIVE) {
            conversation.setStatus(WAITING_OPERATOR);
            conversation.setHandedOffAt(lifecycle.now());
            log.info("Conversation {} handed off to the operators", conversationId);
        }
        conversation.setUpdatedAt(Instant.now());
        return Optional.of(chatMessageRepository.saveAndFlush(message(conversation, SYSTEM, notice)));
    }

    /**
     * Runs the action in a new transaction; when it fails on the "one open conversation per customer" unique index (a
     * parallel request of the same customer has just created one), runs it once more and finds that conversation.
     */
    private <T> T inTransactionWithRetry(Supplier<T> action) {
        try {
            return transactionTemplate.execute(status -> action.get());
        } catch (DataIntegrityViolationException ex) {
            log.debug("Parallel request created the open conversation first, retrying: {}", ex.getMessage());
            return transactionTemplate.execute(status -> action.get());
        }
    }

    private CurrentConversationResponse current(Conversation conversation) {
        return new CurrentConversationResponse(conversationMapper.toResponse(conversation),
            conversationMapper.toMessageResponses(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(conversation.getId())));
    }

    /**
     * The customer's latest conversation, locked, with the time rules applied; null if there is none.
     */
    private Conversation latestLocked(CustomerContext customer) {
        Conversation latest = conversationRepository.findLatestId(customer.customerId())
            .flatMap(conversationRepository::findWithLockById)
            .orElse(null);
        if (latest != null && lifecycle.closeIfTimedOut(latest)) {
            // Flushed now: Hibernate would run the insert of a new open conversation before this update
            conversationRepository.flush();
        }
        return latest;
    }

    private Conversation create(CustomerContext customer) {
        Conversation conversation = new Conversation();
        conversation.setCustomerId(customer.customerId());
        conversation.setStatus(AI_ACTIVE);
        conversation.setExpiresAt(lifecycle.aiSessionEnd(lifecycle.now()));
        // Flush so that the DB-generated timestamps are populated and the unique index is checked here
        conversation = conversationRepository.saveAndFlush(conversation);
        log.debug("Conversation {} created", conversation.getId());
        return conversation;
    }

    private Conversation findOwnLocked(CustomerContext customer, UUID id) {
        Conversation conversation = conversationRepository.findWithLockByIdAndCustomerId(id, customer.customerId())
            .orElseThrow(() -> new ConversationNotFoundException(id));
        lifecycle.closeIfTimedOut(conversation);
        return conversation;
    }

    private Conversation findVisible(CustomerContext customer, UUID id) {
        Conversation conversation = findOwnLocked(customer, id);
        if (!lifecycle.isVisibleToCustomer(conversation)) {
            throw new ConversationNotFoundException(id);
        }
        return conversation;
    }

    private Conversation lockedById(UUID id) {
        return conversationRepository.findWithLockById(id).orElseThrow(() -> new ConversationNotFoundException(id));
    }

    private List<ChatTurn.HistoryMessage> loadHistory(UUID conversationId) {
        int max = properties.chat().maxHistoryMessages();
        if (max == 0) {
            return List.of();
        }
        List<ChatTurn.HistoryMessage> history = new ArrayList<>(chatMessageRepository
            .findByConversationIdAndRoleInOrderByCreatedAtDesc(conversationId, HISTORY_ROLES, Limit.of(max)).stream()
            .map(m -> new ChatTurn.HistoryMessage(m.getRole(), m.getContent()))
            .toList());
        Collections.reverse(history);
        return history;
    }
}
