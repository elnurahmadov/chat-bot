package az.ingress.entrypoint.controller.chat;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class ConversationControllerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/v1/conversations";
    private static final String HEADER = "X-Employee-Username";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fullConversationLifecycle() throws Exception {
        String user = "it.lifecycle";
        String id = createConversation(user, "Məzuniyyət qaydaları");

        mockMvc.perform(get(BASE).header(HEADER, user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].title").value("Məzuniyyət qaydaları"));

        mockMvc.perform(get(BASE + "/{id}", id).header(HEADER, user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt", notNullValue()));

        mockMvc.perform(get(BASE + "/{id}/messages", id).header(HEADER, user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(delete(BASE + "/{id}", id).header(HEADER, user))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(BASE + "/{id}", id).header(HEADER, user))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE).header(HEADER, user))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void createWithoutBodyIsAllowed() throws Exception {
        mockMvc.perform(post(BASE).header(HEADER, "it.nobody"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.createdAt", notNullValue()))
                .andExpect(jsonPath("$.updatedAt", notNullValue()));
    }

    @Test
    void employeeCannotSeeOrDeleteAnotherEmployeesConversation() throws Exception {
        String id = createConversation("it.owner", "Private");

        mockMvc.perform(get(BASE + "/{id}", id).header(HEADER, "it.stranger"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/{id}", id).header(HEADER, "it.stranger"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/{id}", id).header(HEADER, "it.owner"))
                .andExpect(status().isOk());
    }

    @Test
    void missingEmployeeHeaderReturns401ProblemDetail() throws Exception {
        mockMvc.perform(get(BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("error.unauthenticated"));
    }

    @Test
    void notFoundMessageIsLocalized() throws Exception {
        mockMvc.perform(get(BASE + "/{id}", "00000000-0000-0000-0000-000000000000")
                        .header(HEADER, "it.locale")
                        .header("Accept-Language", "az"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("00000000-0000-0000-0000-000000000000 söhbəti tapılmadı."));
    }

    @Test
    void invalidIdReturns400() throws Exception {
        mockMvc.perform(get(BASE + "/{id}", "not-a-uuid").header(HEADER, "it.badid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooLongTitleReturns400() throws Exception {
        mockMvc.perform(post(BASE).header(HEADER, "it.long")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + "a".repeat(256) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    private String createConversation(String user, String title) throws Exception {
        String body = mockMvc.perform(post(BASE).header(HEADER, user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
