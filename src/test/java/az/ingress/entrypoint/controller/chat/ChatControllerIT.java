package az.ingress.entrypoint.controller.chat;

import static az.ingress.ChatTestSupport.ADMIN_HEADER;
import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.OPERATOR_HEADER;
import static az.ingress.ChatTestSupport.ask;
import static az.ingress.ChatTestSupport.askOk;
import static az.ingress.ChatTestSupport.currentConversationId;
import static az.ingress.ChatTestSupport.isClassification;
import static az.ingress.ChatTestSupport.response;
import static az.ingress.ChatTestSupport.stubModel;
import static az.ingress.ChatTestSupport.upload;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The chat flow of a customer. JdbcTemplate is used only to move time-related columns into the past and to inspect rows.
 */
@AutoConfigureMockMvc
class ChatControllerIT extends AbstractIntegrationTest {

    private static final String LLM_ANSWER = "Kəşbek kartla ödənişlərdə 2% təşkil edir.";
    private static final String HANDED_OFF = "Sualınız operatora yönləndirildi. Operatorlarımız iş vaxtı ərzində cavab verəcək.";
    private static final String ABOUT_ASSISTANT = "Mən bankın virtual köməkçisiyəm. Bankın məhsulları, xidmətləri, tarifləri və "
            + "prosedurları ilə bağlı suallarınıza cavab verirəm. Sualınızı yaza bilərsiniz.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void stubModelDefaults() {
        stubModel(chatModel, LLM_ANSWER, "BANK_RELATED");
    }

    @Test
    void answersFromPublicDocumentWithoutShowingSources() throws Exception {
        upload(mockMvc, "Kəşbek kartla ödənişlərdə 2% təşkil edir. " + UUID.randomUUID(), "Kəşbek qaydaları", "PUBLIC");
        String conversationId = currentConversationId(mockMvc, "it.chat.public");

        ask(mockMvc, "it.chat.public", conversationId, "Kəşbek neçə faizdir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(conversationId))
                .andExpect(jsonPath("$.conversationStatus").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.messageId", notNullValue()))
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer").value(LLM_ANSWER))
                .andExpect(jsonPath("$.disclaimer").value("Bu cavab avtomatik yaradılıb."))
                .andExpect(jsonPath("$.sources").doesNotExist());

        // The prompt carries the retrieved chunk inside DOCUMENTS and the question inside QUESTION
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText()).contains("<<<DOCUMENTS", "Kəşbek kartla ödənişlərdə 2% təşkil edir",
                "<<<QUESTION", "Kəşbek neçə faizdir?");
        assertThat(prompt.getValue().getSystemMessage().getText()).contains("Answer ONLY with information", "[[NO_ANSWER]]",
                "NEVER name your sources");
        assertThat(prompt.getValue().getUserMessage().getText()).contains("must never appear in the answer");

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.chat.public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("USER"))
                .andExpect(jsonPath("$[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$[1].sources").doesNotExist());

        // No customer API returns sources or document titles: not the current conversation, not the message list
        String current = mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, "it.chat.public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages", hasSize(2)))
                .andExpect(jsonPath("$.messages[1].sources").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String messages = mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.chat.public"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(List.of(current, messages)).allSatisfy(body -> assertThat(body).doesNotContain("sources", "Kəşbek qaydaları"));

        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId).header(CUSTOMER_HEADER, "it.chat.public"))
                .andExpect(jsonPath("$.title").value("Kəşbek neçə faizdir?"));
    }

    @Test
    void followUpQuestionSendsHistoryToModel() throws Exception {
        upload(mockMvc, "Kəşbek hər ayın sonunda karta köçürülür. " + UUID.randomUUID(), "Kəşbek proseduru", "PUBLIC");
        String conversationId = currentConversationId(mockMvc, "it.chat.followup");
        askOk(mockMvc, "it.chat.followup", conversationId, "Kəşbek haraya köçürülür?");

        askOk(mockMvc, "it.chat.followup", conversationId, "Bəs kəşbek nə vaxt köçürülür?");

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getInstructions().toString()).contains("Kəşbek haraya köçürülür?", LLM_ANSWER);
    }

    @Test
    void documentsOfEveryAccessLevelAreUsedForCustomers() throws Exception {
        // The access level is still stored, but customers get answers from every active document
        String internalId = upload(mockMvc, "Bankda ipoteka krediti 20 ilədək verilir. " + UUID.randomUUID(), "İpoteka", "INTERNAL");
        String defaultId = upload(mockMvc, "Bankda ipoteka üçün ilkin ödəniş 15%-dir. " + UUID.randomUUID(), "İpoteka şərtləri", null);
        String conversationId = currentConversationId(mockMvc, "it.chat.access");

        ask(mockMvc, "it.chat.access", conversationId, "Bankda ipoteka krediti neçə ilə verilir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer").value(LLM_ANSWER));

        mockMvc.perform(get("/api/v1/admin/conversations/{id}/messages", conversationId).header(ADMIN_HEADER, "it.admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(internalId)))
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(defaultId)));
    }

    @Test
    void questionNotAboutTheBankGetsFixedRefusal() throws Exception {
        stubModel(chatModel, LLM_ANSWER, "NOT_BANK_RELATED");
        String conversationId = currentConversationId(mockMvc, "it.chat.offtopic");

        ask(mockMvc, "it.chat.offtopic", conversationId, "2+2 neçədir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer").value("Bu sual bankla əlaqəli olmadığı üçün cavablandıra bilmirəm."));

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(isClassification(prompt.getValue())).isTrue();
        assertThat(prompt.getValue().getUserMessage().getText()).contains("<<<MESSAGE", "2+2 neçədir?");
    }

    @Test
    void questionAboutTheAssistantGetsFixedReplyWithoutHandoff() throws Exception {
        stubModel(chatModel, LLM_ANSWER, "ABOUT_ASSISTANT");
        String conversationId = currentConversationId(mockMvc, "it.chat.about");

        ask(mockMvc, "it.chat.about", conversationId, "Sən hansı suallara cavab verə bilirsən?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer").value(ABOUT_ASSISTANT));
    }

    @Test
    void aboutAssistantMarkerGetsFixedReplyWhenDocumentsMatched() throws Exception {
        stubModel(chatModel, "[[ABOUT_ASSISTANT]]", "BANK_RELATED");
        upload(mockMvc, "Kəşbek ödəniş məbləğindən hesablanır. " + UUID.randomUUID(), "Kəşbek hesablanması", null);
        String conversationId = currentConversationId(mockMvc, "it.chat.about.marker");

        ask(mockMvc, "it.chat.about.marker", conversationId, "Sən kəşbek haqqında hansı suallara cavab verirsən?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.role").value("ASSISTANT"))
                .andExpect(jsonPath("$.answer").value(ABOUT_ASSISTANT));
    }

    @Test
    void greetingGetsPoliteReplyAndClassifierSeesHistory() throws Exception {
        stubModel(chatModel, LLM_ANSWER, "SMALL_TALK");
        String conversationId = currentConversationId(mockMvc, "it.chat.hello");

        ask(mockMvc, "it.chat.hello", conversationId, "Salam")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("AI_ACTIVE"))
                .andExpect(jsonPath("$.answer").value(
                        "Sizə kömək etməyə hazıram. Bankın məhsul və xidmətləri ilə bağlı sualınızı yaza bilərsiniz."));
        askOk(mockMvc, "it.chat.hello", conversationId, "Təşəkkür edirəm");

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getUserMessage().getText()).contains("<<<HISTORY", "Customer: Salam");
    }

    @Test
    void bankQuestionWithoutDocumentsIsHandedOffOnceAndLaterQuestionsGoToOperator() throws Exception {
        String conversationId = currentConversationId(mockMvc, "it.chat.handoff");

        ask(mockMvc, "it.chat.handoff", conversationId, "Kredit kartı necə sifariş edilir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("WAITING_OPERATOR"))
                .andExpect(jsonPath("$.role").value("SYSTEM"))
                .andExpect(jsonPath("$.answer").value(HANDED_OFF))
                .andExpect(jsonPath("$.disclaimer", nullValue()));

        ask(mockMvc, "it.chat.handoff", conversationId, "Bəs illik faizi nə qədərdir?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("WAITING_OPERATOR"))
                .andExpect(jsonPath("$.messageId", nullValue()))
                .andExpect(jsonPath("$.answer", nullValue()));
        askOk(mockMvc, "it.chat.handoff", conversationId, "Cavab gözləyirəm");

        verify(chatModel, times(1)).call(any(Prompt.class));
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.chat.handoff"))
                .andExpect(jsonPath("$[*].role", contains("USER", "SYSTEM", "USER", "USER")));
        String waiting = mockMvc.perform(get("/api/v1/operator/conversations/waiting").header(OPERATOR_HEADER, "it.op"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(waiting, "$[?(@.id == '" + conversationId + "')].id");
        assertThat(ids).hasSize(1);
    }

    @Test
    void noAnswerMarkerHandsOffAndKeepsSourcesForAudit() throws Exception {
        stubModel(chatModel, "[[NO_ANSWER]]", "BANK_RELATED");
        String documentId = upload(mockMvc, "Kəşbek ayın sonunda ödənilir. " + UUID.randomUUID(), "Kəşbek ödənişi", "PUBLIC");
        String conversationId = currentConversationId(mockMvc, "it.chat.marker");

        ask(mockMvc, "it.chat.marker", conversationId, "Kəşbek kredit ödənişinə yönəldilə bilərmi?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationStatus").value("WAITING_OPERATOR"))
                .andExpect(jsonPath("$.role").value("SYSTEM"))
                .andExpect(jsonPath("$.answer").value(HANDED_OFF));

        mockMvc.perform(get("/api/v1/admin/conversations/{id}/messages", conversationId).header(ADMIN_HEADER, "it.admin"))
                .andExpect(jsonPath("$[1].role").value("SYSTEM"))
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(documentId)));

        // Operators see the sources too
        mockMvc.perform(get("/api/v1/operator/conversations/{id}/messages", conversationId).header(OPERATOR_HEADER, "it.operator"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].sources[*].documentId", hasItem(documentId)))
                .andExpect(jsonPath("$[1].sources[*].title", hasItem("Kəşbek ödənişi")));
    }

    @Test
    void personalDataIsMaskedBeforeStorageAndModel() throws Exception {
        String conversationId = currentConversationId(mockMvc, "it.chat.pii");
        askOk(mockMvc, "it.chat.pii", conversationId, "Kartım 4111 1111 1111 1111, email a.b@bank.az — limit necə artırılır?");

        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("[CARD]", "[EMAIL]").doesNotContain("4111 1111 1111 1111", "a.b@bank.az");
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.chat.pii"))
                .andExpect(jsonPath("$[0].content").value("Kartım [CARD], email [EMAIL] — limit necə artırılır?"));
    }

    @Test
    void expiredConversationRejectsQuestionsAndIsClosed() throws Exception {
        String conversationId = currentConversationId(mockMvc, "it.chat.expired");
        jdbcTemplate.update("UPDATE conversation SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", conversationId);

        ask(mockMvc, "it.chat.expired", conversationId, "Kart necə sifariş edilir?")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.conversation.closed"));

        assertThat(jdbcTemplate.queryForMap("SELECT status, close_reason FROM conversation WHERE id = ?::uuid", conversationId))
                .containsEntry("status", "CLOSED").containsEntry("close_reason", "EXPIRED");
    }

    @Test
    void answerIsSavedWhenSessionExpiresWhileItIsGenerated() throws Exception {
        upload(mockMvc, "Kəşbek müddəti uzadıla bilər. " + UUID.randomUUID(), "Kəşbek müddəti", "PUBLIC");
        String conversationId = currentConversationId(mockMvc, "it.chat.slow");
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            jdbcTemplate.update("UPDATE conversation SET expires_at = now() - interval '1 minute' WHERE id = ?::uuid", conversationId);
            return response(LLM_ANSWER);
        });

        ask(mockMvc, "it.chat.slow", conversationId, "Kəşbek müddəti uzadıla bilərmi?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(LLM_ANSWER));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.chat.slow"))
                .andExpect(jsonPath("$[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$[1].content").value(LLM_ANSWER));
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId).header(CUSTOMER_HEADER, "it.chat.slow"))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closeReason").value("EXPIRED"));
    }

    @Test
    void otherCustomersConversationIsNotFound() throws Exception {
        String conversationId = currentConversationId(mockMvc, "it.chat.owner");

        ask(mockMvc, "it.chat.stranger", conversationId, "Kart necə sifariş edilir?")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.conversation.not-found"));
    }

    @Test
    void invalidQuestionsAreRejected() throws Exception {
        String conversationId = currentConversationId(mockMvc, "it.chat.invalid");

        ask(mockMvc, "it.chat.invalid", conversationId, "a".repeat(501))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.question.too-long"));
        ask(mockMvc, "it.chat.invalid", conversationId, "  ").andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/chat").header(CUSTOMER_HEADER, "it.chat.invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Kart necə sifariş edilir?\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"conversationId\":\"" + conversationId + "\",\"question\":\"Kart?\"}"))
                .andExpect(status().isUnauthorized());
    }
}
