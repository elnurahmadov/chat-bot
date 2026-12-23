package az.ingress.controller.chat;

import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static az.ingress.ChatTestSupport.currentConversationId;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import az.ingress.business.client.SpeechToTextClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Voice input in the whole application; every error case is in {@link SpeechControllerTest}.
 */
@AutoConfigureMockMvc
class SpeechControllerIT extends AbstractIntegrationTest {

    private static final MockMultipartFile AUDIO = new MockMultipartFile("audio", "recording.webm", "audio/webm", new byte[10]);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SpeechToTextClient speechToTextClient;

    @Test
    void returnsTheTextWithoutTouchingTheConversation() throws Exception {
        when(speechToTextClient.transcribe(any(), any())).thenReturn("Kəşbek neçə faizdir?");
        String conversationId = currentConversationId(mockMvc, "it.speech");

        mockMvc.perform(multipart("/api/v1/speech/transcribe").file(AUDIO).header(CUSTOMER_HEADER, "it.speech"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Kəşbek neçə faizdir?"));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId).header(CUSTOMER_HEADER, "it.speech"))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId).header(CUSTOMER_HEADER, "it.speech"))
                .andExpect(jsonPath("$.status").value("AI_ACTIVE"));
    }

    @Test
    void customerIdentityIsRequired() throws Exception {
        mockMvc.perform(multipart("/api/v1/speech/transcribe").file(AUDIO)).andExpect(status().isUnauthorized());
    }
}
