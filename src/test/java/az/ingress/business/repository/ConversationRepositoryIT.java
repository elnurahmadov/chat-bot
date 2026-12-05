package az.ingress.business.repository;

import static org.assertj.core.api.Assertions.assertThat;

import az.ingress.AbstractIntegrationTest;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Conversation;
import az.ingress.core.entity.MessageRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class ConversationRepositoryIT extends AbstractIntegrationTest {

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void vectorExtensionIsInstalledByLiquibase() {
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM pg_extension WHERE extname = 'vector'", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void savesConversationWithMessages() {
        Conversation conversation = newConversation("emp.save");
        conversation = conversationRepository.save(conversation);

        ChatMessage message = new ChatMessage();
        message.setConversation(conversation);
        message.setRole(MessageRole.USER);
        message.setContent("Məzuniyyət neçə gündür?");
        chatMessageRepository.save(message);

        assertThat(conversation.getId()).isNotNull();
        assertThat(conversation.getCreatedAt()).isNotNull();
        assertThat(chatMessageRepository.findAllByConversationIdOrderByCreatedAtAsc(conversation.getId()))
                .singleElement()
                .extracting(ChatMessage::getContent)
                .isEqualTo("Məzuniyyət neçə gündür?");
    }

    @Test
    void softDeletedConversationIsHiddenButKeptInDatabase() {
        Conversation conversation = conversationRepository.save(newConversation("emp.delete"));

        conversation.markDeleted("emp.delete");
        conversationRepository.save(conversation);

        assertThat(conversationRepository.findByIdAndEmployeeUsername(conversation.getId(), "emp.delete")).isEmpty();
        assertThat(conversationRepository.findAllByEmployeeUsernameOrderByUpdatedAtDesc("emp.delete")).isEmpty();
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM chatbot.conversation WHERE id = ? AND deleted = true", Integer.class, conversation.getId());
        assertThat(rows).isEqualTo(1);
    }

    private static Conversation newConversation(String username) {
        Conversation conversation = new Conversation();
        conversation.setEmployeeUsername(username);
        conversation.setTitle("Test");
        return conversation;
    }
}
