package az.ingress.entrypoint.controller.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import az.ingress.ChatTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Answers are produced with a question not about the bank: the mocked classifier says NOT_BANK_RELATED and the fixed
 * refusal is a regular AI answer. JdbcTemplate is used only to inspect the database and to change time / delete columns.
 */
@AutoConfigureMockMvc
class FeedbackControllerIT extends AbstractIntegrationTest {

    private static final String HEADER = ChatTestSupport.CUSTOMER_HEADER;
    private static final String FEEDBACK = "/api/v1/messages/{id}/feedback";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void stubModel() {
        ChatTestSupport.stubModel(chatModel, "Cavab.", "NOT_BANK_RELATED");
    }

    @Test
    void ratesAnswer() throws Exception {
        Answer answer = ask("it.fb.up");

        rate("it.fb.up", answer.messageId(), "{\"rating\":\"UP\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.messageId").value(answer.messageId()))
                .andExpect(jsonPath("$.rating").value("UP"))
                .andExpect(jsonPath("$.comment", nullValue()));

        assertThat(feedbackRows(answer.messageId())).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("rating", "UP").containsEntry("deleted", false)
                        .containsEntry("employee_username", "it.fb.up"));
    }

    @Test
    void ratingAgainReplacesPreviousFeedbackAndKeepsHistory() throws Exception {
        Answer answer = ask("it.fb.change");
        rate("it.fb.change", answer.messageId(), "{\"rating\":\"UP\"}").andExpect(status().isCreated());

        rate("it.fb.change", answer.messageId(), "{\"rating\":\"DOWN\",\"comment\":\"Səhvdir, mənim kartım 4111 1111 1111 1111\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value("DOWN"))
                .andExpect(jsonPath("$.comment").value("Səhvdir, mənim kartım [CARD]"));

        List<Map<String, Object>> rows = feedbackRows(answer.messageId());
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("rating", "UP").containsEntry("deleted", true)
                .containsEntry("deleted_by", "it.fb.change");
        assertThat(rows.get(1)).containsEntry("rating", "DOWN").containsEntry("deleted", false)
                .containsEntry("comment", "Səhvdir, mənim kartım [CARD]");
    }

    @Test
    void otherCustomersAnswerIsNotFound() throws Exception {
        Answer answer = ask("it.fb.owner");

        rate("it.fb.stranger", answer.messageId(), "{\"rating\":\"DOWN\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.message.not-found"));
        assertThat(feedbackRows(answer.messageId())).isEmpty();
    }

    @Test
    void questionCannotBeRated() throws Exception {
        Answer answer = ask("it.fb.question");
        String messages = mockMvc.perform(get("/api/v1/conversations/{id}/messages", answer.conversationId())
                        .header(HEADER, "it.fb.question"))
                .andReturn().getResponse().getContentAsString();
        String questionId = JsonPath.read(messages, "$[0].id");

        rate("it.fb.question", questionId, "{\"rating\":\"UP\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.feedback.not-an-answer"));
    }

    @Test
    void answerInDeletedConversationIsNotFound() throws Exception {
        Answer answer = ask("it.fb.deleted");
        jdbcTemplate.update("UPDATE conversation SET deleted = true WHERE id = ?::uuid", answer.conversationId());

        rate("it.fb.deleted", answer.messageId(), "{\"rating\":\"UP\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void answerCannotBeRatedAfterHandoff() throws Exception {
        Answer answer = ask("it.fb.handoff");
        ChatTestSupport.stubModel(chatModel, "Cavab.", "BANK_RELATED");
        ChatTestSupport.askOk(mockMvc, "it.fb.handoff", answer.conversationId(), "Kredit kartı necə sifariş edilir?");

        rate("it.fb.handoff", answer.messageId(), "{\"rating\":\"UP\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.not-ai"));
        assertThat(feedbackRows(answer.messageId())).isEmpty();
    }

    @Test
    void answerCannotBeRatedWhenConversationIsClosed() throws Exception {
        Answer answer = ask("it.fb.expired");
        jdbcTemplate.update("UPDATE conversation SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", answer.conversationId());

        rate("it.fb.expired", answer.messageId(), "{\"rating\":\"DOWN\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.closed"));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        Answer answer = ask("it.fb.invalid");

        rate("it.fb.invalid", answer.messageId(), "{}").andExpect(status().isBadRequest());
        rate("it.fb.invalid", answer.messageId(), "{\"rating\":\"MAYBE\"}").andExpect(status().isBadRequest());
        rate("it.fb.invalid", answer.messageId(), "{\"rating\":\"UP\",\"comment\":\"" + "a".repeat(1001) + "\"}")
                .andExpect(status().isBadRequest());
        rate("it.fb.invalid", UUID.randomUUID().toString(), "{\"rating\":\"UP\"}").andExpect(status().isNotFound());
        assertThat(feedbackRows(answer.messageId())).isEmpty();
    }

    private Answer ask(String customer) throws Exception {
        String conversationId = ChatTestSupport.currentConversationId(mockMvc, customer);
        String body = ChatTestSupport.askOk(mockMvc, customer, conversationId, "What is the weather in Baku tomorrow?");
        return new Answer(conversationId, JsonPath.read(body, "$.messageId"));
    }

    private ResultActions rate(String customer, String messageId, String json) throws Exception {
        return mockMvc.perform(post(FEEDBACK, messageId).header(HEADER, customer)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private List<Map<String, Object>> feedbackRows(String messageId) {
        return jdbcTemplate.queryForList("""
                SELECT rating, comment, employee_username, deleted, deleted_by FROM feedback
                WHERE chat_message_id = ?::uuid ORDER BY created_at, id""", messageId);
    }

    private record Answer(String conversationId, String messageId) {
    }
}
