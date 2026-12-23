package az.ingress.controller.admin;

import static az.ingress.ChatTestSupport.ADMIN_HEADER;
import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.OPERATOR_HEADER;
import static az.ingress.ChatTestSupport.askOk;
import static az.ingress.ChatTestSupport.currentConversationId;
import static az.ingress.ChatTestSupport.stubModel;
import static az.ingress.ChatTestSupport.upload;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Admin chat history. JdbcTemplate is used only to soft-delete a conversation the way earlier versions did (the
 * customer API has no delete any more).
 */
@AutoConfigureMockMvc
class ConversationAdminControllerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/v1/admin/conversations";
    private static final String LLM_ANSWER = "Kəşbek 2%-dir.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void stubModelDefaults() {
        stubModel(chatModel, LLM_ANSWER, "BANK_RELATED");
    }

    @Test
    void historyShowsAiAnswersWithSourcesAndOperatorRepliesSeparately() throws Exception {
        String documentId = upload(mockMvc, "Kəşbek 2%-dir. " + UUID.randomUUID(), "Kəşbek", "PUBLIC");
        String id = currentConversationId(mockMvc, "it.adm.flow");
        askOk(mockMvc, "it.adm.flow", id, "Kəşbek neçə faizdir?");
        // The bank question finds nothing alone and is searched again with the previous question, which finds the
        // cashback chunks; they do not answer it, so the model replies "no answer" and the conversation is handed off
        stubModel(chatModel, "[[NO_ANSWER]]", "BANK_RELATED");
        askOk(mockMvc, "it.adm.flow", id, "Kredit kartının limiti necə artırılır?");
        mockMvc.perform(post("/api/v1/operator/conversations/{id}/take", id).header(OPERATOR_HEADER, "it.adm.op"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/operator/conversations/{id}/messages", id).header(OPERATOR_HEADER, "it.adm.op")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Limit mobil tətbiqdə artırılır.\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get(BASE + "/{id}/messages", id).header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].role", contains("USER", "ASSISTANT", "USER", "SYSTEM", "OPERATOR")))
                .andExpect(jsonPath("$[1].content").value(LLM_ANSWER))
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(documentId)))
                .andExpect(jsonPath("$[1].operatorUsername", nullValue()))
                .andExpect(jsonPath("$[4].content").value("Limit mobil tətbiqdə artırılır."))
                .andExpect(jsonPath("$[4].operatorUsername").value("it.adm.op"))
                .andExpect(jsonPath("$[4].sources", empty()));

        mockMvc.perform(get(BASE).param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].customerId", contains("it.adm.flow")))
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].status", contains("WITH_OPERATOR")))
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].operatorUsername", contains("it.adm.op")))
                .andExpect(jsonPath("$.page.size").value(100));
    }

    @Test
    void softDeletedConversationsStayInHistory() throws Exception {
        String id = currentConversationId(mockMvc, "it.adm.deleted");
        askOk(mockMvc, "it.adm.deleted", id, "Salam, kart necə alınır?");
        jdbcTemplate.update("UPDATE conversation SET deleted = true, deleted_at = now(), deleted_by = 'it.adm.deleted' WHERE id = ?::uuid",
                id);

        mockMvc.perform(get("/api/v1/conversations/{id}", id).header(CUSTOMER_HEADER, "it.adm.deleted"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE).param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$.content[?(@.id == '" + id + "')].deleted", contains(true)));
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void historyIsNewestFirstAndPaged() throws Exception {
        String older = currentConversationId(mockMvc, "it.adm.page1");
        String newer = currentConversationId(mockMvc, "it.adm.page2");

        mockMvc.perform(get(BASE).param("page", "0").param("size", "1").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(newer))
                .andExpect(jsonPath("$.page.number").value(0));
        mockMvc.perform(get(BASE).param("page", "0").param("size", "1").header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(older))));
    }

    @Test
    void handedOffFilterFindsConversationAndMarksTheQuestionTheAiCouldNotAnswer() throws Exception {
        Map<String, Integer> before = filterCounts();
        String id = currentConversationId(mockMvc, "it.adm.handoff");
        askOk(mockMvc, "it.adm.handoff", id, "Kredit kartı necə sifariş edilir? " + UUID.randomUUID());
        askOk(mockMvc, "it.adm.handoff", id, "Cavab gözləyirəm");

        Map<String, Integer> after = filterCounts();
        assertThat(after.get("handedOff")).isEqualTo(before.get("handedOff") + 1);
        assertThat(after.get("unansweredQuestions")).isEqualTo(before.get("unansweredQuestions") + 1);
        assertThat(after.get("lowRating")).isEqualTo(before.get("lowRating"));

        assertThat(listIds("HANDED_OFF")).contains(id);
        assertThat(listIds("LOW_RATING")).doesNotContain(id);
        assertThat(listIds("NEGATIVE_FEEDBACK")).doesNotContain(id);
        // Only the question that went to the operator is marked, not the later ones
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[*].role", contains("USER", "SYSTEM", "USER")))
                .andExpect(jsonPath("$[*].unansweredByAi", contains(true, false, false)))
                .andExpect(jsonPath("$[*].negativeFeedback", contains(false, false, false)));
    }

    @Test
    void unansweredQuestionsAreGroupedMostAskedFirstWithoutOffTopicAndGreetings() throws Exception {
        // Letters only, so the PII masker leaves it alone
        String key = UUID.randomUUID().toString().substring(0, 8).replaceAll("[0-9]", "q");
        Map<String, Integer> before = filterCounts();
        askInNewConversation("it.adm.unans1", "Depozit " + key + " faizi nədir?");
        askInNewConversation("it.adm.unans2", "depozit " + key.toUpperCase(Locale.ROOT) + " faizi nədir");
        askInNewConversation("it.adm.unans3", "  Depozit   " + key + " faizi   nədir?! ");
        askInNewConversation("it.adm.unans4", "Kart " + key + " necə bloklanır?");
        stubModel(chatModel, LLM_ANSWER, "NOT_BANK_RELATED");
        askInNewConversation("it.adm.unans5", "Hava " + key + " necədir?");
        stubModel(chatModel, LLM_ANSWER, "SMALL_TALK");
        askInNewConversation("it.adm.unans6", "Salam " + key);

        assertThat(filterCounts().get("unansweredQuestions")).isEqualTo(before.get("unansweredQuestions") + 2);
        String body = mockMvc.perform(get(BASE + "/unanswered-questions").param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Map<String, Object>> questions = JsonPath.read(body, "$.content");
        List<Map<String, Object>> ours = questions.stream()
                .filter(q -> ((String) q.get("question")).toLowerCase(Locale.ROOT).contains(key))
                .toList();
        assertThat(ours).hasSize(2);
        assertThat(ours.get(0)).containsEntry("question", "Depozit   " + key + " faizi   nədir?!").containsEntry("timesAsked", 3);
        assertThat(ours.get(0).get("lastAskedAt")).isNotNull();
        assertThat(ours.get(1)).containsEntry("question", "Kart " + key + " necə bloklanır?").containsEntry("timesAsked", 1);
    }

    @Test
    void negativeFeedbackFilterFindsConversationAndMarksTheAnswer() throws Exception {
        upload(mockMvc, "Kəşbek 2%-dir. " + UUID.randomUUID(), "Kəşbek", null);
        Map<String, Integer> before = filterCounts();
        String disliked = currentConversationId(mockMvc, "it.adm.down");
        String answer = askOk(mockMvc, "it.adm.down", disliked, "Kəşbek neçə faizdir?");
        feedback("it.adm.down", JsonPath.read(answer, "$.messageId"), "DOWN");
        String liked = currentConversationId(mockMvc, "it.adm.up");
        feedback("it.adm.up", JsonPath.read(askOk(mockMvc, "it.adm.up", liked, "Kəşbek neçə faizdir?"), "$.messageId"), "UP");

        assertThat(filterCounts().get("negativeFeedback")).isEqualTo(before.get("negativeFeedback") + 1);
        assertThat(listIds("NEGATIVE_FEEDBACK")).contains(disliked).doesNotContain(liked);
        mockMvc.perform(get(BASE + "/{id}/messages", disliked).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[*].role", contains("USER", "ASSISTANT")))
                .andExpect(jsonPath("$[*].negativeFeedback", contains(false, true)))
                .andExpect(jsonPath("$[*].unansweredByAi", contains(false, false)));
        mockMvc.perform(get(BASE + "/{id}/messages", liked).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[*].negativeFeedback", contains(false, false)));
    }

    @Test
    void commentToNoFeedbackIsShownMaskedWithTheAnswer() throws Exception {
        upload(mockMvc, "Kəşbek 3%-dir. " + UUID.randomUUID(), "Kəşbek", null);
        String id = currentConversationId(mockMvc, "it.adm.down-comment");
        String messageId = JsonPath.read(askOk(mockMvc, "it.adm.down-comment", id, "Kəşbek neçə faizdir?"), "$.messageId");
        feedback("it.adm.down-comment", messageId, "DOWN");
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[1].negativeFeedback").value(true))
                .andExpect(jsonPath("$[1].negativeFeedbackComment").doesNotExist());

        // The comment panel after "Xeyr" sends "No" again with the comment
        mockMvc.perform(post("/api/v1/messages/{id}/feedback", messageId).header(CUSTOMER_HEADER, "it.adm.down-comment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":\"DOWN\",\"comment\":\"Məlumat köhnədir, yazın: ali@mail.az\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get(BASE + "/{id}/messages", id).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[0].negativeFeedbackComment").doesNotExist())
                .andExpect(jsonPath("$[1].negativeFeedback").value(true))
                .andExpect(jsonPath("$[1].negativeFeedbackComment", allOf(startsWith("Məlumat köhnədir"), not(containsString("ali@mail.az")))));
    }

    @Test
    void lowRatingFilterFindsConversationsRatedOneOrTwoWithStarsAndComment() throws Exception {
        Map<String, Integer> before = filterCounts();
        String low = currentConversationId(mockMvc, "it.adm.low");
        rate("it.adm.low", low, "{\"stars\":2,\"comment\":\"Cavab tam deyildi\"}");
        String good = currentConversationId(mockMvc, "it.adm.good");
        rate("it.adm.good", good, "{\"stars\":4}");

        assertThat(filterCounts().get("lowRating")).isEqualTo(before.get("lowRating") + 1);
        assertThat(listIds("LOW_RATING")).contains(low).doesNotContain(good);
        mockMvc.perform(get(BASE).param("filter", "LOW_RATING").param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$.content[?(@.id == '" + low + "')].ratingStars", contains(2)))
                .andExpect(jsonPath("$.content[?(@.id == '" + low + "')].ratingComment", contains("Cavab tam deyildi")));
        mockMvc.perform(get(BASE).param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$.content[?(@.id == '" + good + "')].ratingStars", contains(4)))
                .andExpect(jsonPath("$.content[?(@.id == '" + good + "')].ratingComment", contains((Object) null)));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        mockMvc.perform(get(BASE).param("filter", "UNKNOWN").header(ADMIN_HEADER, "it.admin")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE + "/unanswered-questions").param("size", "101").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE + "/filter-counts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/unanswered-questions").header(CUSTOMER_HEADER, "it.adm.customer"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/{id}/messages", UUID.randomUUID()).header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE).param("size", "0").header(ADMIN_HEADER, "it.admin")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE).param("size", "101").header(ADMIN_HEADER, "it.admin")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE).header(CUSTOMER_HEADER, "it.adm.customer")).andExpect(status().isUnauthorized());
    }

    private Map<String, Integer> filterCounts() throws Exception {
        String body = mockMvc.perform(get(BASE + "/filter-counts").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private List<String> listIds(String filter) throws Exception {
        String body = mockMvc.perform(get(BASE).param("filter", filter).param("size", "100").header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.content[*].id");
    }

    private void askInNewConversation(String customer, String question) throws Exception {
        askOk(mockMvc, customer, currentConversationId(mockMvc, customer), question);
    }

    private void feedback(String customer, String messageId, String rating) throws Exception {
        mockMvc.perform(post("/api/v1/messages/{id}/feedback", messageId).header(CUSTOMER_HEADER, customer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rating\":\"" + rating + "\"}"))
                .andExpect(status().isCreated());
    }

    private void rate(String customer, String conversationId, String json) throws Exception {
        mockMvc.perform(post("/api/v1/conversations/{id}/rating", conversationId).header(CUSTOMER_HEADER, customer)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());
    }
}
