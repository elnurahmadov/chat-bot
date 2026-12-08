package az.ingress.business.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import az.ingress.AbstractIntegrationTest;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.CloseReason;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.ConversationStatus;
import az.ingress.core.entity.MessageRole;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class ConversationRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private ConversationHistoryViewRepository historyViewRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void vectorExtensionIsInstalledByLiquibase() {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_extension WHERE extname = 'vector'", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void savesConversationWithMessages() {
        Conversation conversation = conversationRepository.save(newConversation("cust.save"));

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(MessageRole.OPERATOR);
        message.setOperatorUsername("op.save");
        message.setContent("Kartınız hazırdır.");
        chatMessageRepository.save(message);

        assertThat(conversation.getId()).isNotNull();
        assertThat(conversation.getCreatedAt()).isNotNull();
        assertThat(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(conversation.getId()))
                .singleElement()
                .satisfies(m -> {
                    assertThat(m.getContent()).isEqualTo("Kartınız hazırdır.");
                    assertThat(m.getOperatorUsername()).isEqualTo("op.save");
                });
    }

    @Test
    void customerCanHaveOnlyOneOpenConversation() {
        Conversation closed = newConversation("cust.unique");
        closed.close(CloseReason.RATED, Instant.now(), "cust.unique");
        conversationRepository.saveAndFlush(closed);
        conversationRepository.saveAndFlush(newConversation("cust.unique"));

        assertThatThrownBy(() -> conversationRepository.saveAndFlush(newConversation("cust.unique")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void softDeletedConversationIsHiddenButKeptForHistory() {
        Conversation conversation = conversationRepository.save(newConversation("cust.delete"));

        conversation.markDeleted("cust.delete");
        conversationRepository.saveAndFlush(conversation);

        assertThat(conversationRepository.findById(conversation.getId())).isEmpty();
        assertThat(historyViewRepository.findById(conversation.getId()))
                .hasValueSatisfying(view -> assertThat(view.isDeleted()).isTrue());
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM chatbot.conversation WHERE id = ? AND deleted = true", Integer.class, conversation.getId());
        assertThat(rows).isEqualTo(1);
    }

    private static Conversation newConversation(String customerId) {
        Conversation conversation = new Conversation();
        conversation.setEmployeeUsername(customerId);
        conversation.setTitle("Test");
        conversation.setStatus(ConversationStatus.AI_ACTIVE);
        conversation.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));
        return conversation;
    }
}
