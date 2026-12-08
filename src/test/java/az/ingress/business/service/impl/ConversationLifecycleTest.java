package az.ingress.business.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.CloseReason;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConversationLifecycleTest {

    private static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");
    private static final Duration DAY = Duration.ofHours(24);

    private final ConversationLifecycle lifecycle = new ConversationLifecycle(properties(), Clock.fixed(NOW, ZoneOffset.UTC));

    static ChatbotProperties properties() {
        return new ChatbotProperties(
                new ChatbotProperties.Rag(5, 0.5),
                new ChatbotProperties.Chat(6),
                new ChatbotProperties.Guardrail(500, 5),
                new ChatbotProperties.Ingestion(500, 50, "INTERNAL", "bge-m3"),
                new ChatbotProperties.Access(List.of("PUBLIC")),
                new ChatbotProperties.Conversation(DAY, DAY, DAY));
    }

    @Test
    void aiConversationExpiresAtTheEndOfTheSessionAndIsDatedThen() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.minusSeconds(1));

        assertThat(lifecycle.closeIfTimedOut(conversation)).isTrue();

        assertThat(conversation.getStatus()).isEqualTo(ConversationStatus.CLOSED);
        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.EXPIRED);
        assertThat(conversation.getClosedAt()).isEqualTo(NOW.minusSeconds(1));
    }

    @Test
    void aiConversationBeforeTheEndStaysOpen() {
        Conversation conversation = conversation(ConversationStatus.AI_ACTIVE, NOW.plusSeconds(1));

        assertThat(lifecycle.closeIfTimedOut(conversation)).isFalse();
        assertThat(lifecycle.isAiSessionOver(conversation)).isFalse();
    }

    @Test
    void handedOffConversationIgnoresTheAiSession() {
        Conversation waiting = conversation(ConversationStatus.WAITING_OPERATOR, NOW.minus(Duration.ofDays(10)));
        Conversation taken = conversation(ConversationStatus.WITH_OPERATOR, NOW.minus(Duration.ofDays(10)));

        assertThat(lifecycle.closeIfTimedOut(waiting)).isFalse();
        assertThat(lifecycle.closeIfTimedOut(taken)).isFalse();
    }

    @Test
    void customerSilentAfterOperatorsReplyClosesConversation() {
        Conversation conversation = conversation(ConversationStatus.WITH_OPERATOR, NOW.minus(Duration.ofDays(3)));
        conversation.setLastCustomerMessageAt(NOW.minus(Duration.ofHours(30)));
        conversation.setLastOperatorReplyAt(NOW.minus(Duration.ofHours(25)));

        assertThat(lifecycle.closeIfTimedOut(conversation)).isTrue();

        assertThat(conversation.getCloseReason()).isEqualTo(CloseReason.CUSTOMER_INACTIVE);
        assertThat(conversation.getClosedAt()).isEqualTo(NOW.minus(Duration.ofHours(1)));
    }

    @Test
    void customerAnsweredAfterOperatorsReplyKeepsConversationOpen() {
        Conversation conversation = conversation(ConversationStatus.WITH_OPERATOR, NOW.minus(Duration.ofDays(3)));
        conversation.setLastOperatorReplyAt(NOW.minus(Duration.ofHours(50)));
        conversation.setLastCustomerMessageAt(NOW.minus(Duration.ofHours(49)));

        assertThat(lifecycle.closeIfTimedOut(conversation)).isFalse();
    }

    @Test
    void operatorReplyWithinTimeoutKeepsConversationOpen() {
        Conversation conversation = conversation(ConversationStatus.WITH_OPERATOR, NOW.minus(Duration.ofDays(3)));
        conversation.setLastOperatorReplyAt(NOW.minus(Duration.ofHours(23)));

        assertThat(lifecycle.closeIfTimedOut(conversation)).isFalse();
    }

    @Test
    void closedConversationIsVisibleForTheViewDurationAfterClosing() {
        Conversation recent = conversation(ConversationStatus.AI_ACTIVE, NOW);
        recent.close(CloseReason.RATED, NOW.minus(Duration.ofHours(23)), "c");
        Conversation old = conversation(ConversationStatus.AI_ACTIVE, NOW);
        old.close(CloseReason.RATED, NOW.minus(Duration.ofHours(24)), "c");

        assertThat(lifecycle.isVisibleToCustomer(recent)).isTrue();
        assertThat(lifecycle.isVisibleToCustomer(old)).isFalse();
        assertThat(lifecycle.isVisibleToCustomer(conversation(ConversationStatus.WAITING_OPERATOR, NOW))).isTrue();
    }

    @Test
    void aiSessionEndIsCreationPlusDuration() {
        assertThat(lifecycle.aiSessionEnd(NOW)).isEqualTo(NOW.plus(DAY));
    }

    private static Conversation conversation(ConversationStatus status, Instant expiresAt) {
        Conversation conversation = new Conversation();
        conversation.setStatus(status);
        conversation.setExpiresAt(expiresAt);
        return conversation;
    }
}
