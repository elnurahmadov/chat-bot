package az.ingress.business.client;

import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.exception.SpeechNotRecognizedException;
import az.ingress.core.exception.SpeechUnavailableException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Client of the self-hosted speech-to-text server (OpenAI-compatible {@code POST /v1/audio/transcriptions}).
 */
@Component
public class SpeechToTextClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Always given: the model must not detect the language.
     */
    private static final String LANGUAGE = "az";

    private final RestClient restClient;
    private final ChatbotProperties.Speech speech;

    public SpeechToTextClient(RestClient.Builder builder, ChatbotProperties properties) {
        this.speech = properties.speech();
        // HTTP/1.1: the JDK client otherwise asks for an h2c upgrade, which Python servers (uvicorn) do not support
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build());
        requestFactory.setReadTimeout(speech.timeout());
        this.restClient = builder.baseUrl(speech.baseUrl()).requestFactory(requestFactory).build();
    }

    /**
     * @param fileName technical name with the extension of the format, never the customer's file name
     * @return the recognized text as the server returned it; may be {@code null} or blank
     */
    public String transcribe(byte[] audio, String fileName) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(audio) {
            @Override
            public String getFilename() {
                return fileName;
            }
        });
        form.add("model", speech.model());
        form.add("response_format", "json");
        form.add("language", LANGUAGE);
        try {
            Transcription transcription = restClient.post()
                .uri("/v1/audio/transcriptions")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(Transcription.class);
            return transcription == null ? null : transcription.text();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.UNSUPPORTED_MEDIA_TYPE)) {
                // The format is accepted but the server cannot decode the content (e.g. a damaged file)
                throw new SpeechNotRecognizedException();
            }
            throw new SpeechUnavailableException(e);
        } catch (RestClientException e) {
            throw new SpeechUnavailableException(e);
        }
    }

    private record Transcription(String text) {
    }
}
