package az.ingress;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Shared helpers of the integration tests: the mocked model and calls of the customer / admin APIs.
 * Questions mentioning {@link FakeEmbeddingModel#TOPIC} find the uploaded "məzuniyyət" documents; all other questions
 * find no document and go to the classifier.
 */
public final class ChatTestSupport {

    public static final String CUSTOMER_HEADER = "X-Customer-Id";
    public static final String OPERATOR_HEADER = "X-Operator-Username";
    public static final String ADMIN_HEADER = "X-Admin-Username";

    /**
     * Text of the classification system prompt ({@code classify-question-system.st}).
     */
    private static final String CLASSIFIER_PROMPT = "You classify a message";

    private ChatTestSupport() {
    }

    /**
     * The mocked model answers answer prompts with {@code answer} and classification prompts with {@code label}.
     */
    public static void stubModel(ChatModel chatModel, String answer, String label) {
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            boolean classification = prompt.getSystemMessage().getText().contains(CLASSIFIER_PROMPT);
            return response(classification ? label : answer);
        });
    }

    public static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                ChatResponseMetadata.builder().model("test-model").build());
    }

    public static boolean isClassification(Prompt prompt) {
        return prompt.getSystemMessage().getText().contains(CLASSIFIER_PROMPT);
    }

    /**
     * POST /conversations/current; returns the response body.
     */
    public static String openCurrent(MockMvc mockMvc, String customer) throws Exception {
        return mockMvc.perform(post("/api/v1/conversations/current").header(CUSTOMER_HEADER, customer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    public static String currentConversationId(MockMvc mockMvc, String customer) throws Exception {
        return JsonPath.read(openCurrent(mockMvc, customer), "$.conversation.id");
    }

    public static ResultActions ask(MockMvc mockMvc, String customer, String conversationId, String question) throws Exception {
        return mockMvc.perform(post("/api/v1/chat").header(CUSTOMER_HEADER, customer).header("Accept-Language", "az")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversationId\":\"" + conversationId + "\",\"question\":\"" + question + "\"}"));
    }

    /**
     * Asks and expects 200; returns the response body.
     */
    public static String askOk(MockMvc mockMvc, String customer, String conversationId, String question) throws Exception {
        return ask(mockMvc, customer, conversationId, question)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /**
     * Uploads a text document; returns its id.
     */
    public static String upload(MockMvc mockMvc, String text, String title, String accessLevel) throws Exception {
        var request = multipart("/api/v1/admin/documents").file(file(text)).param("title", title).param("language", "az")
                .header(ADMIN_HEADER, "it.admin");
        if (accessLevel != null) {
            request.param("accessLevel", accessLevel);
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    public static MockMultipartFile file(String text) {
        return new MockMultipartFile("file", "doc.txt", "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }
}
