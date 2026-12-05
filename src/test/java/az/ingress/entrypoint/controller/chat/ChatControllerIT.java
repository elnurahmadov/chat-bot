package az.ingress.entrypoint.controller.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class ChatControllerIT extends AbstractIntegrationTest {

    private static final String CHAT = "/api/v1/chat";
    private static final String DOCUMENTS = "/api/v1/admin/documents";
    private static final String HEADER = "X-Employee-Username";
    private static final String LLM_ANSWER = "İllik əsas məzuniyyət 21 təqvim günüdür. (Mənbə: Məzuniyyət qaydaları)";

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void stubModel() {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage(LLM_ANSWER))),
                ChatResponseMetadata.builder().model("test-model").build()));
    }

    @Test
    void answersFromUploadedDocumentWithSourcesAndDisclaimer() throws Exception {
        String documentId = upload("İllik əsas məzuniyyət 21 təqvim günüdür. " + UUID.randomUUID(), "Məzuniyyət qaydaları", null);

        String body = mockMvc.perform(post(CHAT).header(HEADER, "it.chat").header("Accept-Language", "az")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"İllik məzuniyyət neçə gündür?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId", notNullValue()))
                .andExpect(jsonPath("$.messageId", notNullValue()))
                .andExpect(jsonPath("$.answer").value(LLM_ANSWER))
                .andExpect(jsonPath("$.sources[*].documentId", hasItem(documentId)))
                .andExpect(jsonPath("$.disclaimer").value(
                        "Bu cavab daxili sənədlər əsasında avtomatik yaradılıb. Zəhmət olmasa, göstərilən mənbələrlə yoxlayın."))
                .andReturn().getResponse().getContentAsString();

        // The prompt carries the retrieved chunk inside the DOCUMENTS section and the question inside QUESTION
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        String userText = prompt.getValue().getUserMessage().getText();
        assertThat(userText).contains("<<<DOCUMENTS", "İllik əsas məzuniyyət 21 təqvim günüdür", "<<<QUESTION",
                "İllik məzuniyyət neçə gündür?");
        assertThat(prompt.getValue().getSystemMessage().getText()).contains("Answer ONLY with information");

        // Question and answer are stored in the conversation, the answer with its sources
        String conversationId = JsonPath.read(body, "$.conversationId");
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(HEADER, "it.chat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(documentId)));
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId).header(HEADER, "it.chat"))
                .andExpect(jsonPath("$.title").value("İllik məzuniyyət neçə gündür?"));
    }

    @Test
    void followUpQuestionSendsHistoryToModel() throws Exception {
        upload("Məzuniyyət ərizəsi HR sisteminə verilir. " + UUID.randomUUID(), "Məzuniyyət proseduru", null);
        String first = ask("it.followup", null, "Məzuniyyət ərizəsi haraya verilir?");
        String conversationId = JsonPath.read(first, "$.conversationId");

        ask("it.followup", conversationId, "Bəs məzuniyyət üçün nə qədər əvvəl?");

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, org.mockito.Mockito.times(2)).call(prompts.capture());
        String allMessages = prompts.getAllValues().get(1).getInstructions().toString();
        assertThat(allMessages).contains("Məzuniyyət ərizəsi haraya verilir?", LLM_ANSWER);
    }

    @Test
    void unrelatedQuestionGetsFixedAnswerWithoutCallingModel() throws Exception {
        mockMvc.perform(post(CHAT).header(HEADER, "it.offtopic").header("Accept-Language", "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the weather in Baku tomorrow?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(
                        "I don't have information on this question in the bank's documents. Please contact the responsible department."))
                .andExpect(jsonPath("$.sources", hasSize(0)));
        verify(chatModel, never()).call(any(Prompt.class));
    }

    @Test
    void documentAboveEmployeeAccessLevelIsNeverUsed() throws Exception {
        String secretId = upload("Gizli: rəhbərlik üçün xüsusi məzuniyyət qaydası. " + UUID.randomUUID(), "Gizli qayda", "SECRET");

        mockMvc.perform(post(CHAT).header(HEADER, "it.access")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Rəhbərlik üçün xüsusi məzuniyyət qaydası nədir?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[*].documentId", not(hasItem(secretId))));
    }

    @Test
    void personalDataIsMaskedBeforeStorageAndModel() throws Exception {
        upload("Kart üzrə məzuniyyət bonusu qaydası. " + UUID.randomUUID(), "Bonus", null);
        String body = ask("it.pii", null, "Kartım 4111 1111 1111 1111, email a.b@bank.az — məzuniyyət bonusu varmı?");
        String conversationId = JsonPath.read(body, "$.conversationId");

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("[CARD]", "[EMAIL]").doesNotContain("4111 1111 1111 1111", "a.b@bank.az");
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(HEADER, "it.pii"))
                .andExpect(jsonPath("$[0].content").value("Kartım [CARD], email [EMAIL] — məzuniyyət bonusu varmı?"));
    }

    @Test
    void tooLongQuestionIsRejected() throws Exception {
        mockMvc.perform(post(CHAT).header(HEADER, "it.long")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"" + "a".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.question.too-long"));
    }

    @Test
    void blankQuestionIsRejected() throws Exception {
        mockMvc.perform(post(CHAT).header(HEADER, "it.blank")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sameFileCannotBeUploadedTwice() throws Exception {
        String text = "Məzuniyyət təkrar fayl. " + UUID.randomUUID();
        upload(text, "Birinci", null);
        mockMvc.perform(multipart(DOCUMENTS).file(file(text)).header(HEADER, "it.admin"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.document.duplicate"));
    }

    @Test
    void uploadedDocumentsAreListed() throws Exception {
        String id = upload("Məzuniyyət siyahı testi. " + UUID.randomUUID(), "Siyahı", null);
        mockMvc.perform(get(DOCUMENTS).header(HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)));
    }

    private String ask(String user, String conversationId, String question) throws Exception {
        String conversation = conversationId == null ? "null" : "\"" + conversationId + "\"";
        return mockMvc.perform(post(CHAT).header(HEADER, user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":" + conversation + ",\"question\":\"" + question + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String upload(String text, String title, String accessLevel) throws Exception {
        var request = multipart(DOCUMENTS).file(file(text)).param("title", title).param("language", "az").header(HEADER, "it.admin");
        if (accessLevel != null) {
            request.param("accessLevel", accessLevel);
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chunkCount").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static MockMultipartFile file(String text) {
        return new MockMultipartFile("file", "doc.txt", "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }
}
