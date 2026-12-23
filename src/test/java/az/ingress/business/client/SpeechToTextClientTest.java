package az.ingress.business.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.exception.SpeechNotRecognizedException;
import az.ingress.core.exception.SpeechUnavailableException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

/**
 * Real HTTP calls to a stub of the speech-to-text server.
 */
class SpeechToTextClientTest {

    private static final byte[] AUDIO = "fake-audio-bytes".getBytes(StandardCharsets.UTF_8);

    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    @AfterEach
    void stopServer() {
        release.countDown();
        server.stop(0);
    }

    @Test
    void sendsTheAudioAsAnOpenAiTranscriptionRequest() {
        respond(200, "{\"text\":\"Kəşbek neçə faizdir?\"}");

        assertThat(client(Duration.ofSeconds(5)).transcribe(AUDIO, "audio.webm")).isEqualTo("Kəşbek neçə faizdir?");

        assertThat(requestBody.get()).contains("name=\"file\"", "filename=\"audio.webm\"", "fake-audio-bytes",
                "name=\"model\"", "test-model").containsPattern("(?s)name=\"language\".*?\r\n\r\naz\r\n");
    }

    @Test
    void undecodableAudioIsNotRecognized() {
        respond(415, "{\"detail\":\"Failed to decode audio\"}");

        assertThatThrownBy(() -> client(Duration.ofSeconds(5)).transcribe(AUDIO, "audio.webm"))
                .isInstanceOf(SpeechNotRecognizedException.class);
    }

    @Test
    void serverErrorAndMissingModelAreUnavailable() {
        respond(500, "oops");
        assertThatThrownBy(() -> client(Duration.ofSeconds(5)).transcribe(AUDIO, "audio.webm"))
                .isInstanceOf(SpeechUnavailableException.class);

        server.removeContext("/v1/audio/transcriptions");
        respond(404, "{\"detail\":\"Model is not installed locally\"}");
        assertThatThrownBy(() -> client(Duration.ofSeconds(5)).transcribe(AUDIO, "audio.webm"))
                .isInstanceOf(SpeechUnavailableException.class);
    }

    @Test
    void stoppedServerIsUnavailable() {
        SpeechToTextClient client = client(Duration.ofSeconds(5));
        server.stop(0);

        assertThatThrownBy(() -> client.transcribe(AUDIO, "audio.webm")).isInstanceOf(SpeechUnavailableException.class);
    }

    @Test
    void timeoutIsUnavailable() {
        server.createContext("/v1/audio/transcriptions", exchange -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        assertThatThrownBy(() -> client(Duration.ofMillis(200)).transcribe(AUDIO, "audio.webm"))
                .isInstanceOf(SpeechUnavailableException.class);
    }

    private void respond(int status, String json) {
        server.createContext("/v1/audio/transcriptions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private SpeechToTextClient client(Duration timeout) {
        String baseUrl = "http://localhost:" + server.getAddress().getPort();
        ChatbotProperties.Speech speech =
                new ChatbotProperties.Speech(true, baseUrl, "test-model", DataSize.ofMegabytes(5), timeout);
        return new SpeechToTextClient(RestClient.builder(), new ChatbotProperties(null, null, null, null, null, speech));
    }
}
