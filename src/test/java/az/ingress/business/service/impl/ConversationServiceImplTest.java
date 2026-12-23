package az.ingress.business.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import az.ingress.business.dto.RateConversationRequest;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.mapper.ConversationMapperImpl;
import az.ingress.business.repository.ChatMessageRepository;
import az.ingress.business.repository.ConversationRatingRepository;
import az.ingress.business.repository.ConversationRepository;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatTurn;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.enums.CloseReason;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationRating;
import az.ingress.core.enums.ConversationStatus;
import az.ingress.core.enums.MessageRole;
import az.ingress.core.exception.ConversationClosedException;
import az.ingress.core.exception.ConversationNotFoundException;
import az.ingress.core.exception.NotAiConversationException;
import az.ingress.core.security.CustomerContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class ConversationServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");
    private static final CustomerContext CUSTOMER = new CustomerContext("cust.one");
    private static final AnswerRecord NOTICE = new AnswerRecord("Sualınız operatora yönləndirildi.", null, null, null, 5, List.of());
    private static final AnswerRecord GOODBYE = new AnswerRecord("Bizimlə əlaqə saxladığınız üçün təşəkkür edirik!", "test-model", 10, 2, 5, List.of());

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private ConversationRatingRepository ratingRepository;

    @Mock
    private TransactionTemplate transactionTemplate;

    private ConversationServiceImpl service;

    @BeforeEach
    void setUp() {
        ConversationLifecycle lifecycle = new ConversationLifecycle(ConversationLifecycleTest.properties(), Clock.fixed(NOW, ZoneOffset.UTC));
        service = new ConversationServiceImpl(conversationRepository, chatMessageRepository, ratingRepository, new ConversationMapperImpl(),
                ConversationLifecycleTest.properties(), lifecycle, new PiiMasker(), transactionTemplate);
    }

    @Test
    void questionInExpiredConversationClosesItAndIsRejected() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.minusSeconds(60));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.startTurn(CUSTOMER, conversation.getId(), "Sual"))
                .isInstanceOf(ConversationClosedException.class);

        assertThat(conversation.getStatus()).isEqualTo(ConversationStatus.CLOSED);
        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.EXPIRED);
        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void questionInHandedOffConversationIsStoredForTheOperatorWithoutHistory() {
        Conversation conversation = conversation(ConversationStatus.WAITING_OPERATOR, NOW.minus(Duration.ofDays(3)));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));
        when(chatMessageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ChatTurn turn = service.startTurn(CUSTOMER, conversation.getId(), "Cavab gözləyirəm");

        assertThat(turn.answeredByOperator()).isTrue();
        assertThat(turn.history()).isEmpty();
        assertThat(conversation.getLastCustomerMessageAt()).isEqualTo(NOW);
        ArgumentCaptor<ChatMessage> saved = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(MessageRole.USER);
        verify(chatMessageRepository, never()).findByConversationIdAndRoleInOrderByCreatedAtDesc(any(), any(), any());
    }

    @Test
    void conversationIsHandedOffOnlyOnce() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.plusSeconds(60));
        when(conversationRepository.findWithLockById(conversation.getId())).thenReturn(Optional.of(conversation));
        when(chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<ChatMessage> first = service.handOff(conversation.getId(), NOTICE);
        Instant handedOffAt = conversation.getHandedOffAt();
        conversation.setStatus(ConversationStatus.WITH_OPERATOR);
        Optional<ChatMessage> second = service.handOff(conversation.getId(), NOTICE);

        assertThat(first).hasValueSatisfying(m -> assertThat(m.getRole()).isEqualTo(MessageRole.SYSTEM));
        assertThat(second).isPresent();
        assertThat(handedOffAt).isEqualTo(NOW);
        assertThat(conversation.getStatus()).isEqualTo(ConversationStatus.WITH_OPERATOR);
        assertThat(conversation.getHandedOffAt()).isEqualTo(handedOffAt);
    }

    @Test
    void closedConversationIsNotHandedOff() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.minusSeconds(60));
        conversation.close(CloseReason.EXPIRED, NOW.minusSeconds(60), "system");
        when(conversationRepository.findWithLockById(conversation.getId())).thenReturn(Optional.of(conversation));

        assertThat(service.handOff(conversation.getId(), NOTICE)).isEmpty();
        verify(chatMessageRepository, never()).saveAndFlush(any());
    }

    @Test
    void handedOffConversationCannotBeRated() {
        Conversation conversation = conversation(ConversationStatus.WITH_OPERATOR, NOW.plusSeconds(60));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.rate(CUSTOMER, conversation.getId(), new RateConversationRequest(5, null)))
                .isInstanceOf(NotAiConversationException.class);
        verify(ratingRepository, never()).saveAndFlush(any());
    }

    // --- goodbye ---

    @Test
    void goodbyeStoresTheReplyAndClosesTheConversationAsCustomerEnded() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.plusSeconds(60));
        when(conversationRepository.findWithLockById(conversation.getId())).thenReturn(Optional.of(conversation));
        when(chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ChatMessage saved = service.saveAnswerAndEnd(conversation.getId(), "cust.one", GOODBYE);

        assertThat(saved.getRole()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(saved.getContent()).isEqualTo(GOODBYE.content());
        assertThat(conversation.getStatus()).isEqualTo(ConversationStatus.CLOSED);
        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.CUSTOMER_ENDED);
        assertThat(conversation.getClosedAt()).isEqualTo(NOW);
        assertThat(conversation.getClosedBy()).isEqualTo("cust.one");
    }

    @Test
    void goodbyeAfterTheAiSessionEndedKeepsTheExpiredReason() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.minusSeconds(60));
        when(conversationRepository.findWithLockById(conversation.getId())).thenReturn(Optional.of(conversation));
        when(chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.saveAnswerAndEnd(conversation.getId(), "cust.one", GOODBYE);

        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.EXPIRED);
    }

    // --- rating of a conversation the customer ended ---

    @Test
    void customerEndedConversationCanBeRatedAndKeepsItsCloseReason() {
        Conversation conversation = customerEnded(NOW.minus(Duration.ofHours(23)));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));
        when(ratingRepository.existsByConversationId(conversation.getId())).thenReturn(false);
        when(ratingRepository.saveAndFlush(any(ConversationRating.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.rate(CUSTOMER, conversation.getId(), new RateConversationRequest(2, "Cavab gec gəldi"));

        ArgumentCaptor<ConversationRating> rating = ArgumentCaptor.forClass(ConversationRating.class);
        verify(ratingRepository).saveAndFlush(rating.capture());
        assertThat(rating.getValue().getStars()).isEqualTo((short) 2);
        assertThat(conversation.getStatus()).isEqualTo(ConversationStatus.CLOSED);
        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.CUSTOMER_ENDED);
        assertThat(conversation.getClosedAt()).isEqualTo(NOW.minus(Duration.ofHours(23)));
    }

    @Test
    void customerEndedConversationCannotBeRatedTwice() {
        Conversation conversation = customerEnded(NOW.minus(Duration.ofMinutes(5)));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));
        when(ratingRepository.existsByConversationId(conversation.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.rate(CUSTOMER, conversation.getId(), new RateConversationRequest(5, null)))
                .isInstanceOf(ConversationClosedException.class);
        verify(ratingRepository, never()).saveAndFlush(any());
    }

    @Test
    void customerEndedConversationCannotBeRatedAfterTheViewPeriod() {
        Conversation conversation = customerEnded(NOW.minus(Duration.ofHours(24)));
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.rate(CUSTOMER, conversation.getId(), new RateConversationRequest(5, null)))
                .isInstanceOf(ConversationClosedException.class);
        verify(ratingRepository, never()).saveAndFlush(any());
    }

    @Test
    void conversationClosedForAnotherReasonCannotBeRated() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.plusSeconds(60));
        conversation.close(CloseReason.OPERATOR_CLOSED, NOW.minusSeconds(60), "op");
        when(conversationRepository.findWithLockByIdAndCustomerId(conversation.getId(), "cust.one"))
                .thenReturn(Optional.of(conversation));

        assertThatThrownBy(() -> service.rate(CUSTOMER, conversation.getId(), new RateConversationRequest(5, null)))
                .isInstanceOf(ConversationClosedException.class);
        verify(ratingRepository, never()).saveAndFlush(any());
    }

    private static Conversation customerEnded(Instant closedAt) {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, closedAt.plus(Duration.ofHours(1)));
        conversation.close(CloseReason.CUSTOMER_ENDED, closedAt, "cust.one");
        return conversation;
    }

    @Test
    void foreignOrMissingConversationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(conversationRepository.findWithLockByIdAndCustomerId(id, "cust.one")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMessages(CUSTOMER, id)).isInstanceOf(ConversationNotFoundException.class);
        verify(chatMessageRepository, never()).findAllByConversationIdOrderByCreatedAtAsc(any());
    }

    private static Conversation conversation(ConversationStatus status, Instant expiresAt) {
        Conversation conversation = new Conversation();
        conversation.setId(UUID.randomUUID());
        conversation.setCustomerId("cust.one");
        conversation.setStatus(status);
        conversation.setExpiresAt(expiresAt);
        return conversation;
    }
}
