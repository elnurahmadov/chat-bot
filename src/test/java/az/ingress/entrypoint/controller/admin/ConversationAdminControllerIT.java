package az.ingress.entrypoint.controller.admin;

import static az.ingress.ChatTestSupport.ADMIN_HEADER;
import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.OPERATOR_HEADER;
import static az.ingress.ChatTestSupport.askOk;
import static az.ingress.ChatTestSupport.currentConversationId;
import static az.ingress.ChatTestSupport.stubModel;
import static az.ingress.ChatTestSupport.upload;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Admin chat history. JdbcTemplate is used only to soft-delete a conversation the way the employee phase did (the
 * customer API has no delete any more).
 */
@AutoConfigureMockMvc
class ConversationAdminControllerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/v1/admin/conversations";
    private static final String LLM_ANSWER = "Məzuniyyət 21 gündür.";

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
        String documentId = upload(mockMvc, "Məzuniyyət 21 gündür. " + UUID.randomUUID(), "Məzuniyyət", "PUBLIC");
        String id = currentConversationId(mockMvc, "it.adm.flow");
        askOk(mockMvc, "it.adm.flow", id, "Məzuniyyət neçə gündür?");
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
    void invalidRequestsAreRejected() throws Exception {
        mockMvc.perform(get(BASE + "/{id}/messages", UUID.randomUUID()).header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE).param("size", "0").header(ADMIN_HEADER, "it.admin")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE).param("size", "101").header(ADMIN_HEADER, "it.admin")).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE).header(CUSTOMER_HEADER, "it.adm.customer")).andExpect(status().isUnauthorized());
    }
}
