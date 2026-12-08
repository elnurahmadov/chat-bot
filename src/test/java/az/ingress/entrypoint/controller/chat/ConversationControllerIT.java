package az.ingress.entrypoint.controller.chat;

import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.ask;
import static az.ingress.ChatTestSupport.currentConversationId;
import static az.ingress.ChatTestSupport.openCurrent;
import static az.ingress.ChatTestSupport.stubModel;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The customer's conversation lifecycle. JdbcTemplate is used only to move time-related columns into the past and to
 * inspect rows.
 */
@AutoConfigureMockMvc
class ConversationControllerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/v1/conversations";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void stubModelDefaults() {
        stubModel(chatModel, "Cavab.", "BANK_RELATED");
    }

    @Test
    void currentStartsConversationAndReturnsTheSameOneLater() throws Exception {
        String body = openCurrent(mockMvc, "it.conv.current");
        String id = JsonPath.read(body, "$.conversation.id");
        assertThat((String) JsonPath.read(body, "$.conversation.status")).isEqualTo("AI_ACTIVE");
        assertThat((String) JsonPath.read(body, "$.conversation.expiresAt")).isNotNull();
        assertThat((List<?>) JsonPath.read(body, "$.messages")).isEmpty();

        assertThat(currentConversationId(mockMvc, "it.conv.current")).isEqualTo(id);
        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.closeReason", nullValue()))
                .andExpect(jsonPath("$.createdAt", notNullValue()));
    }

    @Test
    void parallelCurrentRequestsCreateOnlyOneOpenConversation() throws Exception {
        int requests = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        try {
            List<Future<String>> results = IntStream.range(0, requests)
                    .mapToObj(i -> executor.submit((Callable<String>) () -> {
                        start.await();
                        return currentConversationId(mockMvc, "it.conv.parallel");
                    }))
                    .toList();
            start.countDown();
            List<String> ids = results.stream().map(ConversationControllerIT::resultOf).distinct().toList();
            assertThat(ids).hasSize(1);
        } finally {
            executor.shutdownNow();
        }
        Integer open = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM conversation WHERE employee_username = 'it.conv.parallel' AND status <> 'CLOSED'", Integer.class);
        assertThat(open).isEqualTo(1);
    }

    @Test
    void newConversationIsRejectedWhileOneIsOpen() throws Exception {
        currentConversationId(mockMvc, "it.conv.open");

        mockMvc.perform(post(BASE + "/new").header(CUSTOMER_HEADER, "it.conv.open"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.open-exists"));
    }

    @Test
    void expiredConversationIsShownWithReasonUntilCustomerStartsNewOne() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.expired");
        jdbcTemplate.update("UPDATE conversation SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", id);

        mockMvc.perform(post(BASE + "/current").header(CUSTOMER_HEADER, "it.conv.expired"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("CLOSED"))
                .andExpect(jsonPath("$.conversation.closeReason").value("EXPIRED"))
                .andExpect(jsonPath("$.conversation.closedAt", notNullValue()));

        String body = mockMvc.perform(post(BASE + "/new").header(CUSTOMER_HEADER, "it.conv.expired"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversation.id", not(id)))
                .andExpect(jsonPath("$.conversation.status").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.messages", hasSize(0)))
                .andReturn().getResponse().getContentAsString();
        assertThat(currentConversationId(mockMvc, "it.conv.expired")).isEqualTo(JsonPath.read(body, "$.conversation.id"));
    }

    @Test
    void conversationClosedLongerThanViewDurationIsReplacedImmediately() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.old");
        jdbcTemplate.update("""
                UPDATE conversation SET created_at = now() - interval '3 days', expires_at = now() - interval '2 days'
                WHERE id = ?::uuid""", id);

        String newId = currentConversationId(mockMvc, "it.conv.old");

        assertThat(newId).isNotEqualTo(id);
        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.old"))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForMap("SELECT status, close_reason FROM conversation WHERE id = ?::uuid", id))
                .containsEntry("status", "CLOSED").containsEntry("close_reason", "EXPIRED");
    }

    @Test
    void ratedConversationIsShownFor24HoursAfterClosingThenReplacedAutomatically() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.rated-old");
        rate("it.conv.rated-old", id, "{\"stars\":5}").andExpect(status().isCreated());

        // Closed 23 hours ago: still shown with its reason, nothing new is created
        jdbcTemplate.update("UPDATE conversation SET closed_at = now() - interval '23 hours' WHERE id = ?::uuid", id);
        mockMvc.perform(post(BASE + "/current").header(CUSTOMER_HEADER, "it.conv.rated-old"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("CLOSED"))
                .andExpect(jsonPath("$.conversation.closeReason").value("RATED"));

        // Closed more than 24 hours ago: opening the chat starts a new conversation at once
        jdbcTemplate.update("UPDATE conversation SET closed_at = now() - interval '25 hours' WHERE id = ?::uuid", id);
        mockMvc.perform(post(BASE + "/current").header(CUSTOMER_HEADER, "it.conv.rated-old"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.id", not(id)))
                .andExpect(jsonPath("$.conversation.status").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.messages", hasSize(0)));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM conversation WHERE employee_username = 'it.conv.rated-old'", Integer.class)).isEqualTo(2);
    }

    @Test
    void ratingClosesConversation() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.rate");

        rate("it.conv.rate", id, "{\"stars\":5,\"comment\":\"Əla. Kartım 4111 1111 1111 1111\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversationId").value(id))
                .andExpect(jsonPath("$.stars").value(5))
                .andExpect(jsonPath("$.comment").value("Əla. Kartım [CARD]"));

        mockMvc.perform(post(BASE + "/current").header(CUSTOMER_HEADER, "it.conv.rate"))
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("CLOSED"))
                .andExpect(jsonPath("$.conversation.closeReason").value("RATED"));
        rate("it.conv.rate", id, "{\"stars\":4}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.closed"));
        ask(mockMvc, "it.conv.rate", id, "Kart necə sifariş edilir?")
                .andExpect(status().isConflict());
        Map<String, Object> rating = jdbcTemplate.queryForMap(
                "SELECT stars, customer_id, deleted FROM conversation_rating WHERE conversation_id = ?::uuid", id);
        assertThat(rating).containsEntry("customer_id", "it.conv.rate").containsEntry("deleted", false);
        assertThat(((Number) rating.get("stars")).intValue()).isEqualTo(5);
    }

    @Test
    void conversationWithOperatorCannotBeRated() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.rate-op");
        ask(mockMvc, "it.conv.rate-op", id, "Kredit limiti necə artırılır?")
                .andExpect(jsonPath("$.conversationStatus").value("WAITING_OPERATOR"));

        rate("it.conv.rate-op", id, "{\"stars\":3}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.not-ai"));
    }

    @Test
    void invalidRatingsAreRejected() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.rate-invalid");

        rate("it.conv.rate-invalid", id, "{}").andExpect(status().isBadRequest());
        rate("it.conv.rate-invalid", id, "{\"stars\":0}").andExpect(status().isBadRequest());
        rate("it.conv.rate-invalid", id, "{\"stars\":6}").andExpect(status().isBadRequest());
        rate("it.conv.rate-invalid", id, "{\"stars\":5,\"comment\":\"" + "a".repeat(1001) + "\"}").andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.rate-invalid"))
                .andExpect(jsonPath("$.status").value("AI_ACTIVE"));
    }

    @Test
    void customerCannotSeeAnotherCustomersConversation() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.owner");

        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.stranger"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(CUSTOMER_HEADER, "it.conv.stranger"))
                .andExpect(status().isNotFound());
        rate("it.conv.stranger", id, "{\"stars\":1}").andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.owner"))
                .andExpect(status().isOk());
    }

    @Test
    void listAndDeleteEndpointsNoLongerExist() throws Exception {
        String id = currentConversationId(mockMvc, "it.conv.removed");

        mockMvc.perform(get(BASE).header(CUSTOMER_HEADER, "it.conv.removed")).andExpect(status().is4xxClientError());
        mockMvc.perform(delete(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.removed")).andExpect(status().is4xxClientError());
        mockMvc.perform(post(BASE).header(CUSTOMER_HEADER, "it.conv.removed")).andExpect(status().is4xxClientError());
        mockMvc.perform(get(BASE + "/{id}", id).header(CUSTOMER_HEADER, "it.conv.removed")).andExpect(status().isOk());
    }

    @Test
    void missingCustomerHeaderReturns401ProblemDetail() throws Exception {
        mockMvc.perform(post(BASE + "/current"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("error.unauthenticated"));
    }

    @Test
    void notFoundMessageIsLocalized() throws Exception {
        mockMvc.perform(get(BASE + "/{id}", "00000000-0000-0000-0000-000000000000")
                        .header(CUSTOMER_HEADER, "it.conv.locale")
                        .header("Accept-Language", "az"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("00000000-0000-0000-0000-000000000000 söhbəti tapılmadı."));
    }

    @Test
    void invalidIdReturns400() throws Exception {
        mockMvc.perform(get(BASE + "/{id}", "not-a-uuid").header(CUSTOMER_HEADER, "it.conv.badid"))
                .andExpect(status().isBadRequest());
    }

    private ResultActions rate(String customer, String id, String json) throws Exception {
        return mockMvc.perform(post(BASE + "/{id}/rating", id).header(CUSTOMER_HEADER, customer)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String resultOf(Future<String> future) {
        try {
            return future.get();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
