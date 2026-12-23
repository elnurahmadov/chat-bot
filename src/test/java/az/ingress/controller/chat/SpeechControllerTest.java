package az.ingress.controller.chat;

import static az.ingress.ChatTestSupport.CUSTOMER_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.business.client.SpeechToTextClient;
import az.ingress.business.guardrail.InFlightTranscriptionLimiter;
import az.ingress.business.service.impl.SpeechServiceImpl;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.exception.GlobalExceptionHandler;
import az.ingress.core.exception.SpeechUnavailableException;
import az.ingress.core.security.HeaderIdentityResolver;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.unit.DataSize;

/**
 * The endpoint with the real service and error handling; only the speech-to-text server client is a mock.
 */
@ExtendWith(OutputCaptureExtension.class)
class SpeechControllerTest {

    private static final int MAX_FILE_SIZE = 1000;

    private final SpeechToTextClient client = mock(SpeechToTextClient.class);
    private final MockMvc mockMvc = mockMvc(true);

    @Test
    void returnsTheCleanedText() throws Exception {
        when(client.transcribe(any(), eq("audio.webm"))).thenReturn("  Kəşbek \n neçə   faizdir? ");

        transcribe(mockMvc, "audio/webm;codecs=opus", 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Kəşbek neçə faizdir?"));
    }

    @ParameterizedTest
    @CsvSource({"audio/webm,webm", "audio/ogg;codecs=opus,ogg", "audio/wav,wav", "audio/mpeg,mp3", "audio/mp4,mp4", "audio/x-m4a,m4a"})
    void acceptsTheFormatsOfTheBrowsers(String contentType, String extension) throws Exception {
        when(client.transcribe(any(), any())).thenReturn("Salam");

        transcribe(mockMvc, contentType, 10).andExpect(status().isOk());

        verify(client).transcribe(any(), eq("audio." + extension));
    }

    @Test
    void textIsCutToTheMaxQuestionLength() throws Exception {
        when(client.transcribe(any(), any())).thenReturn("a".repeat(600));

        transcribe(mockMvc, "audio/webm", 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("a".repeat(500)));
    }

    @Test
    void emptyResultAndEmptyFileAre422() throws Exception {
        when(client.transcribe(any(), any())).thenReturn("  \n ");
        expectError(transcribe(mockMvc, "audio/webm", 10), 422, "error.speech.not-recognized",
                "Səs tanınmadı. Zəhmət olmasa, yenidən cəhd edin.");

        expectError(transcribe(mockMvc, "audio/webm", 0), 422, "error.speech.not-recognized",
                "Səs tanınmadı. Zəhmət olmasa, yenidən cəhd edin.");
    }

    @Test
    void fileOverTheLimitIs413() throws Exception {
        expectError(transcribe(mockMvc, "audio/webm", MAX_FILE_SIZE + 1), 413, "error.speech.too-large",
                "Səs yazısı çox uzundur. Maksimum 60 saniyə.");
        verifyNoInteractions(client);
    }

    @Test
    void otherFormatIs415() throws Exception {
        for (String contentType : new String[]{"text/plain", "audio/flac", "not a type", null}) {
            expectError(transcribe(mockMvc, contentType, 10), 415, "error.speech.unsupported-format", "Bu səs formatı dəstəklənmir.");
        }
        verifyNoInteractions(client);
    }

    @Test
    void unavailableServerIs503AndTheCustomerCanTryAgain() throws Exception {
        when(client.transcribe(any(), any())).thenThrow(new SpeechUnavailableException(new RuntimeException())).thenReturn("Salam");

        expectError(transcribe(mockMvc, "audio/webm", 10), 503, "error.speech.unavailable",
                "Səs xidməti müvəqqəti əlçatan deyil. Zəhmət olmasa, sualınızı yazın.");
        transcribe(mockMvc, "audio/webm", 10).andExpect(status().isOk());
    }

    @Test
    void secondRequestOfTheSameCustomerIs429WhileTheFirstRuns() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(client.transcribe(any(), any())).thenAnswer(invocation -> {
            started.countDown();
            release.await(10, TimeUnit.SECONDS);
            return "Salam";
        }).thenReturn("Salam");
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> {
            try {
                return transcribe(mockMvc, "audio/webm", 10).andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try {
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

            expectError(transcribe(mockMvc, "audio/webm", 10), 429, "error.speech.busy", "Əvvəlki səs yazınız hələ emal olunur.");
            transcribe(mockMvc, "customer-2", "audio/webm", 10).andExpect(status().isOk());
        } finally {
            release.countDown();
        }
        assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(200);
    }

    @Test
    void switchedOffIs404() throws Exception {
        transcribe(mockMvc(false), "audio/webm", 10).andExpect(status().isNotFound());
        verifyNoInteractions(client);
    }

    @Test
    void recognizedTextIsNotLogged(CapturedOutput output) throws Exception {
        when(client.transcribe(any(), any())).thenReturn("Mənim FIN kodum 5ABC123");

        transcribe(mockMvc, "audio/webm", 10).andExpect(status().isOk());

        assertThat(output.getAll()).contains("fileSize=10 bytes", "textLength=23").doesNotContain("FIN kodum", "5ABC123");
    }

    private static void expectError(ResultActions result, int status, String code, String detail) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.detail").value(detail));
    }

    private static ResultActions transcribe(MockMvc mockMvc, String contentType, int size) throws Exception {
        return transcribe(mockMvc, "customer-1", contentType, size);
    }

    private static ResultActions transcribe(MockMvc mockMvc, String customer, String contentType, int size) throws Exception {
        return mockMvc.perform(multipart("/api/v1/speech/transcribe")
                .file(new MockMultipartFile("audio", "recording", contentType, new byte[size]))
                .header(CUSTOMER_HEADER, customer));
    }

    private MockMvc mockMvc(boolean enabled) {
        ChatbotProperties properties = new ChatbotProperties(null, null, new ChatbotProperties.Guardrail(500, 5), null, null,
                new ChatbotProperties.Speech(enabled, "http://stt", "test-model", DataSize.ofBytes(MAX_FILE_SIZE),
                        Duration.ofSeconds(5)));
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages_az");
        messageSource.setDefaultEncoding("UTF-8");
        SpeechController controller = new SpeechController(
                new SpeechServiceImpl(properties, client, new InFlightTranscriptionLimiter()));
        return MockMvcBuilders.standaloneSetup(controller)
                .setCustomArgumentResolvers(new HeaderIdentityResolver())
                .setControllerAdvice(new GlobalExceptionHandler(messageSource))
                .build();
    }
}
