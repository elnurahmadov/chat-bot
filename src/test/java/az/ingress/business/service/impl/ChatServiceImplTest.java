package az.ingress.business.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.business.guardrail.InFlightQuestionLimiter;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.rag.ChunkMetadata;
import az.ingress.business.rag.DocumentRetrievalService;
import az.ingress.business.rag.QuestionClassifier;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatTurn;
import az.ingress.business.service.ConversationService;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.Conversation;
import az.ingress.core.enums.CloseReason;
import az.ingress.core.enums.ConversationStatus;
import az.ingress.core.enums.MessageRole;
import az.ingress.core.enums.QuestionCategory;
import az.ingress.core.prompt.PromptTemplates;
import az.ingress.core.security.CustomerContext;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ByteArrayResource;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

    private static final UUID CONVERSATION_ID = UUID.randomUUID();
    private static final CustomerContext CUSTOMER = new CustomerContext("customer-1");
    private static final String PREVIOUS_QUESTION = "Nağd kredit müddəti nə qədərdir?";
    private static final String QUESTION = "bəs məbləğ?";
    private static final String THANKS = "sağ olun";
    private static final String GOODBYE = "sağ olun, hələlik";
    private static final String LANGUAGE = "Azerbaijani";
    private static final String USER_PROMPT = "DOCUMENTS:{documents}\nQUESTION:{question}";
    private static final List<ChatTurn.HistoryMessage> HISTORY = List.of(
            new ChatTurn.HistoryMessage(MessageRole.USER, PREVIOUS_QUESTION),
            new ChatTurn.HistoryMessage(MessageRole.ASSISTANT, "Nağd kredit 59 aya qədər verilir."));

    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatModel chatModel;
    @Mock
    private PromptTemplates prompts;
    @Mock
    private ConversationService conversationService;
    @Mock
    private DocumentRetrievalService retrievalService;
    @Mock
    private QuestionClassifier questionClassifier;
    @Mock
    private PiiMasker piiMasker;
    @Mock
    private InFlightQuestionLimiter inFlightLimiter;

    @BeforeEach
    void setLocale() {
        LocaleContextHolder.setLocale(Locale.of("az"));
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    // --- search text ---

    @Test
    void searchQueryWithoutHistoryIsTheQuestion() {
        assertThat(ChatServiceImpl.searchQuery(true, List.of(), QUESTION)).isEqualTo(QUESTION);
    }

    @Test
    void searchQueryPrependsTheLastCustomerQuestion() {
        List<ChatTurn.HistoryMessage> history = List.of(
                new ChatTurn.HistoryMessage(MessageRole.USER, "Kartı necə sifariş edim?"),
                new ChatTurn.HistoryMessage(MessageRole.ASSISTANT, "Mobil tətbiqdə."),
                new ChatTurn.HistoryMessage(MessageRole.USER, PREVIOUS_QUESTION),
                new ChatTurn.HistoryMessage(MessageRole.ASSISTANT, "59 aya qədər."));

        assertThat(ChatServiceImpl.searchQuery(true, history, QUESTION)).isEqualTo(PREVIOUS_QUESTION + " " + QUESTION);
    }

    @Test
    void searchQueryWithoutCustomerQuestionInHistoryIsTheQuestion() {
        List<ChatTurn.HistoryMessage> history = List.of(new ChatTurn.HistoryMessage(MessageRole.ASSISTANT, "Salam!"));

        assertThat(ChatServiceImpl.searchQuery(true, history, QUESTION)).isEqualTo(QUESTION);
    }

    @Test
    void searchQueryWhenDisabledIsTheQuestion() {
        assertThat(ChatServiceImpl.searchQuery(false, HISTORY, QUESTION)).isEqualTo(QUESTION);
    }

    // --- follow-up search ---

    @Test
    void bankFollowUpIsSearchedAgainWithThePreviousQuestion() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.BANK_RELATED, null));
        when(retrievalService.retrieve(PREVIOUS_QUESTION + " " + QUESTION)).thenReturn(List.of(chunk()));
        stubModel("Nağd kredit üzrə məbləğ 500 AZN-dən 30 000 AZN-ə qədərdir.");
        stubSaveAnswer();

        ChatAnswerResponse response = service(true, chatClient()).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.answer()).isEqualTo("Nağd kredit üzrə məbləğ 500 AZN-dən 30 000 AZN-ə qədərdir.");
        verify(conversationService, never()).handOff(any(), any());
        // The model gets the new question alone, the history as messages
        Prompt prompt = modelPrompt();
        assertThat(prompt.getUserMessage().getText()).contains("QUESTION:" + QUESTION)
                .doesNotContain(PREVIOUS_QUESTION);
        assertThat(prompt.getInstructions()).extracting(m -> m.getText())
                .startsWith(PREVIOUS_QUESTION, "Nağd kredit 59 aya qədər verilir.");
        // Classifier and answer tokens are both stored
        ArgumentCaptor<AnswerRecord> answer = ArgumentCaptor.forClass(AnswerRecord.class);
        verify(conversationService).saveAnswer(eq(CONVERSATION_ID), answer.capture());
        assertThat(answer.getValue().promptTokens()).isEqualTo(10 + 100);
        assertThat(answer.getValue().completionTokens()).isEqualTo(2 + 20);
    }

    @Test
    void bankFollowUpWithoutChunksIsHandedOff() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.BANK_RELATED, null));
        stubHandOff();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.role()).isEqualTo(MessageRole.SYSTEM);
        verify(retrievalService).retrieve(PREVIOUS_QUESTION + " " + QUESTION);
        verifyNoInteractions(chatClient);
    }

    @Test
    void bankFollowUpTheModelCannotAnswerIsHandedOff() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.BANK_RELATED, null));
        when(retrievalService.retrieve(PREVIOUS_QUESTION + " " + QUESTION)).thenReturn(List.of(chunk()));
        stubModel(PromptTemplates.NO_ANSWER_MARKER);
        stubHandOff();

        ChatAnswerResponse response = service(true, chatClient()).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.role()).isEqualTo(MessageRole.SYSTEM);
        verify(conversationService, never()).saveAnswer(any(), any());
    }

    @Test
    void thanksIsNotSearchedWithThePreviousQuestion() {
        stubTurn(THANKS);
        when(questionClassifier.classify(HISTORY, THANKS, LANGUAGE)).thenReturn(classification(QuestionCategory.SMALL_TALK, null));
        stubSaveAnswer();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, THANKS));

        assertThat(response.answer()).isEqualTo("Sizə kömək etməyə hazıram. Bankın məhsul və xidmətləri ilə bağlı sualınızı yaza bilərsiniz.");
        verify(retrievalService).retrieve(THANKS);
        verify(retrievalService, never()).retrieve(PREVIOUS_QUESTION + " " + THANKS);
        verify(conversationService, never()).handOff(any(), any());
    }

    @Test
    void disabledSettingHandsABankQuestionOffWithoutASecondSearch() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.BANK_RELATED, null));
        stubHandOff();

        ChatAnswerResponse response = service(false).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.role()).isEqualTo(MessageRole.SYSTEM);
        verify(retrievalService).retrieve(QUESTION);
        verify(retrievalService, never()).retrieve(PREVIOUS_QUESTION + " " + QUESTION);
    }

    @Test
    void bankQuestionWithoutACustomerQuestionInTheHistoryIsHandedOffWithoutASecondSearch() {
        List<ChatTurn.HistoryMessage> history = List.of(new ChatTurn.HistoryMessage(MessageRole.ASSISTANT, "Salam!"));
        when(inFlightLimiter.acquire(anyString())).thenReturn(() -> { });
        when(piiMasker.mask(QUESTION)).thenReturn(QUESTION);
        when(conversationService.startTurn(CUSTOMER, CONVERSATION_ID, QUESTION))
                .thenReturn(new ChatTurn(CONVERSATION_ID, UUID.randomUUID(), ConversationStatus.AI_ACTIVE, history));
        when(retrievalService.retrieve(QUESTION)).thenReturn(List.of());
        when(questionClassifier.classify(history, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.BANK_RELATED, null));
        stubHandOff();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.role()).isEqualTo(MessageRole.SYSTEM);
        verify(retrievalService).retrieve(QUESTION);
        verifyNoMoreInteractions(retrievalService);
    }

    @Test
    void chunksForTheQuestionAloneSkipTheClassifier() {
        stubTurn(QUESTION);
        when(retrievalService.retrieve(QUESTION)).thenReturn(List.of(chunk()));
        stubModel("Nağd kredit üzrə məbləğ 500 AZN-dən 30 000 AZN-ə qədərdir.");
        stubSaveAnswer();

        service(true, chatClient()).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        verifyNoInteractions(questionClassifier);
        verify(retrievalService, never()).retrieve(PREVIOUS_QUESTION + " " + QUESTION);
    }

    @ParameterizedTest
    @CsvSource({"az, Azerbaijani", "ru, Russian", "en, English", "de, English"})
    void classifierGetsTheLanguageOfTheReplyTemplate(String locale, String language) {
        LocaleContextHolder.setLocale(Locale.of(locale));
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, language)).thenReturn(classification(QuestionCategory.SMALL_TALK, null));
        stubSaveAnswer();

        service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        verify(questionClassifier).classify(HISTORY, QUESTION, language);
    }

    // --- fixed replies ---

    @Test
    void thanksGetsTheFixedReplyAndTheConversationStaysOpen() {
        stubTurn(THANKS);
        when(questionClassifier.classify(HISTORY, THANKS, LANGUAGE)).thenReturn(classification(QuestionCategory.THANKS, null));
        stubSaveAnswer();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, THANKS));

        assertThat(response.answer()).isEqualTo("Buyurun! Əlavə sualınız varsa, yaza bilərsiniz.");
        assertThat(response.ratingRequested()).isFalse();
        verify(conversationService, never()).saveAnswerAndEnd(any(), any(), any());
    }

    @Test
    void goodbyeClosesTheConversationAndRequestsARating() {
        stubTurn(GOODBYE);
        when(questionClassifier.classify(HISTORY, GOODBYE, LANGUAGE)).thenReturn(classification(QuestionCategory.GOODBYE, null));
        Conversation conversation = new Conversation();
        conversation.close(CloseReason.CUSTOMER_ENDED, Instant.now(), CUSTOMER.customerId());
        ChatMessage saved = new ChatMessage();
        saved.setConversation(conversation);
        when(conversationService.saveAnswerAndEnd(eq(CONVERSATION_ID), eq(CUSTOMER.customerId()), any(AnswerRecord.class))).thenReturn(saved);

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, GOODBYE));

        assertThat(response.answer()).isEqualTo("Bizimlə əlaqə saxladığınız üçün təşəkkür edirik! Xidmətimizi qiymətləndirə bilərsiniz.");
        assertThat(response.conversationStatus()).isEqualTo(ConversationStatus.CLOSED);
        assertThat(response.ratingRequested()).isTrue();
        verify(retrievalService, never()).retrieve(PREVIOUS_QUESTION + " " + GOODBYE);
        verify(conversationService, never()).saveAnswer(any(), any());
    }

    @Test
    void goodbyeInAConversationThatCouldNotBeEndedRequestsNoRating() {
        stubTurn(GOODBYE);
        when(questionClassifier.classify(HISTORY, GOODBYE, LANGUAGE)).thenReturn(classification(QuestionCategory.GOODBYE, null));
        Conversation conversation = new Conversation();
        conversation.close(CloseReason.EXPIRED, Instant.now(), "system");
        ChatMessage saved = new ChatMessage();
        saved.setConversation(conversation);
        when(conversationService.saveAnswerAndEnd(eq(CONVERSATION_ID), eq(CUSTOMER.customerId()), any(AnswerRecord.class))).thenReturn(saved);

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, GOODBYE));

        assertThat(response.ratingRequested()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ConversationStatus.class, names = {"WAITING_OPERATOR", "WITH_OPERATOR"})
    void goodbyeInAConversationWithTheOperatorsOnlyStoresTheMessage(ConversationStatus status) {
        when(inFlightLimiter.acquire(anyString())).thenReturn(() -> { });
        when(piiMasker.mask(GOODBYE)).thenReturn(GOODBYE);
        when(conversationService.startTurn(CUSTOMER, CONVERSATION_ID, GOODBYE))
                .thenReturn(new ChatTurn(CONVERSATION_ID, UUID.randomUUID(), status, List.of()));

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, GOODBYE));

        assertThat(response.conversationStatus()).isEqualTo(status);
        assertThat(response.messageId()).isNull();
        assertThat(response.ratingRequested()).isFalse();
        verifyNoInteractions(retrievalService, questionClassifier);
        verify(conversationService, never()).saveAnswerAndEnd(any(), any(), any());
    }

    @Test
    void notBankRelatedNamesTheTopic() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE))
                .thenReturn(classification(QuestionCategory.NOT_BANK_RELATED, "Məzuniyyət pulu"));
        stubSaveAnswer();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.answer()).isEqualTo(
                "Məzuniyyət pulu haqqında məlumatım yoxdur. Mən yalnız bankın məhsul və xidmətləri ilə bağlı suallara cavab verə bilirəm.");
    }

    @Test
    void notBankRelatedWithoutTopicUsesTheGeneralRefusal() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.NOT_BANK_RELATED, null));
        stubSaveAnswer();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.answer()).isEqualTo("Bu sual bankla əlaqəli olmadığı üçün cavablandıra bilmirəm.");
    }

    @Test
    void abusiveMessageGetsTheApologyAndStaysWithTheAi() {
        stubTurn(QUESTION);
        when(questionClassifier.classify(HISTORY, QUESTION, LANGUAGE)).thenReturn(classification(QuestionCategory.ABUSIVE, null));
        stubSaveAnswer();

        ChatAnswerResponse response = service(true).ask(CUSTOMER, new ChatQuestionRequest(CONVERSATION_ID, QUESTION));

        assertThat(response.answer())
                .isEqualTo("Narahatlığa görə üzr istəyirik. Sizə kömək etmək istəyirik, zəhmət olmasa sualınızı yazın.");
        assertThat(response.role()).isEqualTo(MessageRole.ASSISTANT);
        verify(conversationService, never()).handOff(any(), any());
    }

    private ChatServiceImpl service(boolean includePreviousQuestion, ChatClient client) {
        ChatbotProperties properties = new ChatbotProperties(
                new ChatbotProperties.Rag(5, 0.5, includePreviousQuestion),
                new ChatbotProperties.Chat(6),
                new ChatbotProperties.Guardrail(500, 5),
                null, null);
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        return new ChatServiceImpl(client, prompts, conversationService, retrievalService, questionClassifier, piiMasker,
                inFlightLimiter, properties, messageSource);
    }

    private ChatServiceImpl service(boolean includePreviousQuestion) {
        return service(includePreviousQuestion, chatClient);
    }

    /**
     * A real client over the mocked {@link ChatModel}, so that the prompt sent to the model can be checked.
     */
    private ChatClient chatClient() {
        return ChatClient.create(chatModel);
    }

    private void stubModel(String answer) {
        when(prompts.userPrompt()).thenReturn(new ByteArrayResource(USER_PROMPT.getBytes(StandardCharsets.UTF_8)));
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(answer))),
                ChatResponseMetadata.builder().model("test-model").usage(new DefaultUsage(100, 20)).build()));
    }

    private Prompt modelPrompt() {
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        return prompt.getValue();
    }

    private static Document chunk() {
        return Document.builder()
                .id(UUID.randomUUID().toString())
                .text("Nağd kredit: məbləğ 500-30 000 AZN, müddət 59 aya qədər.")
                .metadata(Map.of(ChunkMetadata.DOCUMENT_ID, UUID.randomUUID().toString(), ChunkMetadata.TITLE, "Nağd kredit"))
                .score(0.8)
                .build();
    }

    private void stubTurn(String question) {
        when(inFlightLimiter.acquire(anyString())).thenReturn(() -> { });
        when(piiMasker.mask(question)).thenReturn(question);
        when(conversationService.startTurn(CUSTOMER, CONVERSATION_ID, question))
                .thenReturn(new ChatTurn(CONVERSATION_ID, UUID.randomUUID(), ConversationStatus.AI_ACTIVE, HISTORY));
        lenient().when(retrievalService.retrieve(anyString())).thenReturn(List.of());
    }

    private void stubHandOff() {
        Conversation conversation = new Conversation();
        conversation.setStatus(ConversationStatus.WAITING_OPERATOR);
        ChatMessage saved = new ChatMessage();
        saved.setConversation(conversation);
        when(conversationService.handOff(eq(CONVERSATION_ID), any(AnswerRecord.class))).thenReturn(Optional.of(saved));
    }

    private void stubSaveAnswer() {
        Conversation conversation = new Conversation();
        ChatMessage saved = new ChatMessage();
        saved.setConversation(conversation);
        when(conversationService.saveAnswer(eq(CONVERSATION_ID), any(AnswerRecord.class))).thenReturn(saved);
    }

    private static QuestionClassifier.Classification classification(QuestionCategory category, String topic) {
        return new QuestionClassifier.Classification(category, topic, "test-model", 10, 2);
    }
}
