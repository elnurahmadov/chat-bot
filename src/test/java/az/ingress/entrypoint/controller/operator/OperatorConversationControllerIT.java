package az.ingress.entrypoint.controller.operator;

import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.OPERATOR_HEADER;
import static az.ingress.ChatTestSupport.ask;
import static az.ingress.ChatTestSupport.currentConversationId;
import static az.ingress.ChatTestSupport.stubModel;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Operators' work on handed-off conversations. Conversations are handed off by a question about the bank that no
 * document matches (the mocked classifier says BANK_RELATED). JdbcTemplate is used only to move time-related columns
 * into the past.
 */
@AutoConfigureMockMvc
class OperatorConversationControllerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/v1/operator/conversations";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void stubModelDefaults() {
        stubModel(chatModel, "Cavab.", "BANK_RELATED");
    }

    @Test
    void operatorTakesRepliesAndClosesConversation() throws Exception {
        String id = handedOff("it.op.flow");

        mockMvc.perform(get(BASE + "/waiting").header(OPERATOR_HEADER, "it.op.one"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(OPERATOR_HEADER, "it.op.one"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].role", contains("USER", "SYSTEM")));

        operator("it.op.one", "/{id}/take", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITH_OPERATOR"))
                .andExpect(jsonPath("$.operatorUsername").value("it.op.one"))
                .andExpect(jsonPath("$.customerId").value("it.op.flow"));

        // Taken: gone from everybody's queue, only in the taker's own list, nobody else can reply
        mockMvc.perform(get(BASE + "/waiting").header(OPERATOR_HEADER, "it.op.two"))
                .andExpect(jsonPath("$[*].id", not(hasItem(id))));
        mockMvc.perform(get(BASE + "/mine").header(OPERATOR_HEADER, "it.op.one"))
                .andExpect(jsonPath("$[*].id", hasItem(id)));
        mockMvc.perform(get(BASE + "/mine").header(OPERATOR_HEADER, "it.op.two"))
                .andExpect(jsonPath("$[*].id", not(hasItem(id))));
        operator("it.op.two", "/{id}/take", id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.already-taken"))
                .andExpect(jsonPath("$.detail").value("Bu söhbət artıq götürülüb."));
        mockMvc.perform(get(BASE + "/{id}/messages", id).header(OPERATOR_HEADER, "it.op.two"))
                .andExpect(status().isNotFound());
        reply("it.op.two", id, "Mən cavab verirəm").andExpect(status().isNotFound());

        reply("it.op.one", id, "Kartı mobil tətbiqdə sifariş edə bilərsiniz.")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("OPERATOR"))
                .andExpect(jsonPath("$.operatorUsername").value("it.op.one"));

        // The customer sees the reply when opening the chat and can keep asking; the AI is not called again
        mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, "it.op.flow"))
                .andExpect(jsonPath("$.conversation.status").value("WITH_OPERATOR"))
                .andExpect(jsonPath("$.messages[2].role").value("OPERATOR"))
                .andExpect(jsonPath("$.messages[2].content").value("Kartı mobil tətbiqdə sifariş edə bilərsiniz."))
                .andExpect(jsonPath("$.messages[2].operatorUsername").doesNotExist());
        ask(mockMvc, "it.op.flow", id, "Bəs çatdırılma neçə gün çəkir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("WITH_OPERATOR"))
                .andExpect(jsonPath("$.messageId", nullValue()));
        verify(chatModel, times(1)).call(any(Prompt.class));

        operator("it.op.one", "/{id}/close", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, "it.op.flow"))
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("CLOSED"))
                .andExpect(jsonPath("$.conversation.closeReason").value("OPERATOR_CLOSED"));
        ask(mockMvc, "it.op.flow", id, "Sual").andExpect(status().isConflict());
        reply("it.op.one", id, "Əlavə").andExpect(status().isConflict());
        mockMvc.perform(get(BASE + "/mine").header(OPERATOR_HEADER, "it.op.one"))
                .andExpect(jsonPath("$[*].id", not(hasItem(id))));
    }

    @Test
    void operatorCanPutConversationBackIntoQueue() throws Exception {
        String id = handedOff("it.op.release");
        operator("it.op.first", "/{id}/take", id).andExpect(status().isOk());

        operator("it.op.first", "/{id}/release", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_OPERATOR"))
                .andExpect(jsonPath("$.operatorUsername", nullValue()));

        mockMvc.perform(get(BASE + "/waiting").header(OPERATOR_HEADER, "it.op.second"))
                .andExpect(jsonPath("$[*].id", hasItem(id)));
        operator("it.op.second", "/{id}/take", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatorUsername").value("it.op.second"));
        operator("it.op.first", "/{id}/release", id).andExpect(status().isNotFound());
    }

    @Test
    void onlyOneOfParallelTakesSucceeds() throws Exception {
        String id = handedOff("it.op.race");
        int operators = 6;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(operators);
        List<Integer> statuses;
        try {
            List<Future<Integer>> results = IntStream.range(0, operators)
                    .mapToObj(i -> executor.submit((Callable<Integer>) () -> {
                        start.await();
                        return operator("it.op.racer" + i, "/{id}/take", id).andReturn().getResponse().getStatus();
                    }))
                    .toList();
            start.countDown();
            statuses = results.stream().map(OperatorConversationControllerIT::resultOf).toList();
        } finally {
            executor.shutdownNow();
        }

        assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(operators - 1);
    }

    @Test
    void conversationIsClosedWhenCustomerDoesNotWriteAfterOperatorsReply() throws Exception {
        String id = handedOff("it.op.inactive");
        operator("it.op.inactive-op", "/{id}/take", id).andExpect(status().isOk());
        reply("it.op.inactive-op", id, "Zəhmət olmasa, kart nömrəsini yazın.").andExpect(status().isCreated());
        jdbcTemplate.update("UPDATE conversation SET last_customer_message_at = now() - interval '26 hours', last_operator_reply_at = now() - interval '25 hours' WHERE id = ?::uuid", id);

        mockMvc.perform(get(BASE + "/mine").header(OPERATOR_HEADER, "it.op.inactive-op"))
                .andExpect(jsonPath("$[*].id", not(hasItem(id))));
        mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, "it.op.inactive"))
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("CLOSED"))
                .andExpect(jsonPath("$.conversation.closeReason").value("CUSTOMER_INACTIVE"));
    }

    @Test
    void conversationStaysOpenWhenCustomerWroteAfterOperatorsReply() throws Exception {
        String id = handedOff("it.op.active");
        operator("it.op.active-op", "/{id}/take", id).andExpect(status().isOk());
        reply("it.op.active-op", id, "Hansı kart?").andExpect(status().isCreated());
        ask(mockMvc, "it.op.active", id, "Debet kartı").andExpect(status().isOk());
        jdbcTemplate.update("""
                UPDATE conversation SET last_operator_reply_at = now() - interval '3 days',
                last_customer_message_at = now() - interval '2 days' WHERE id = ?::uuid""", id);

        mockMvc.perform(get(BASE + "/mine").header(OPERATOR_HEADER, "it.op.active-op"))
                .andExpect(jsonPath("$[*].id", hasItem(id)));
        reply("it.op.active-op", id, "Debet kartı filialda verilir.").andExpect(status().isCreated());
    }

    @Test
    void handedOffConversationDoesNotExpireAndWaitingOneIsNeverClosed() throws Exception {
        String id = handedOff("it.op.waiting");
        jdbcTemplate.update("""
                UPDATE conversation SET created_at = now() - interval '5 days', expires_at = now() - interval '4 days',
                handed_off_at = now() - interval '5 days' WHERE id = ?::uuid""", id);

        mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, "it.op.waiting"))
                .andExpect(jsonPath("$.conversation.id").value(id))
                .andExpect(jsonPath("$.conversation.status").value("WAITING_OPERATOR"));
        mockMvc.perform(get(BASE + "/waiting").header(OPERATOR_HEADER, "it.op.any"))
                .andExpect(jsonPath("$[*].id", hasItem(id)));
        ask(mockMvc, "it.op.waiting", id, "Hələ də cavab gözləyirəm").andExpect(status().isOk());
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        String id = handedOff("it.op.invalid");
        operator("it.op.invalid-op", "/{id}/take", id).andExpect(status().isOk());

        reply("it.op.invalid-op", id, "  ").andExpect(status().isBadRequest());
        reply("it.op.invalid-op", id, "a".repeat(2001)).andExpect(status().isBadRequest());
        operator("it.op.invalid-op", "/{id}/take", UUID.randomUUID().toString()).andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/waiting")).andExpect(status().isUnauthorized());
        // A customer id is not an operator identity
        mockMvc.perform(get(BASE + "/waiting").header(CUSTOMER_HEADER, "it.op.invalid")).andExpect(status().isUnauthorized());
    }

    @Test
    void aiConversationIsNotVisibleToOperators() throws Exception {
        String id = currentConversationId(mockMvc, "it.op.ai");

        mockMvc.perform(get(BASE + "/{id}/messages", id).header(OPERATOR_HEADER, "it.op.curious"))
                .andExpect(status().isNotFound());
        operator("it.op.curious", "/{id}/take", id).andExpect(status().isNotFound());
    }

    private String handedOff(String customer) throws Exception {
        String id = currentConversationId(mockMvc, customer);
        ask(mockMvc, customer, id, "Kredit kartı necə sifariş edilir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("WAITING_OPERATOR"));
        return id;
    }

    private ResultActions operator(String operator, String path, String id) throws Exception {
        return mockMvc.perform(post(BASE + path, id).header(OPERATOR_HEADER, operator).header("Accept-Language", "az"));
    }

    private ResultActions reply(String operator, String id, String content) throws Exception {
        return mockMvc.perform(post(BASE + "/{id}/messages", id).header(OPERATOR_HEADER, operator)
                .header("Accept-Language", "az")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\"}"));
    }

    private static Integer resultOf(Future<Integer> future) {
        try {
            return future.get();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
