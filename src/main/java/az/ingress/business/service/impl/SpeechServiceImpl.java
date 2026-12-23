package az.ingress.business.service.impl;

import az.ingress.business.client.SpeechToTextClient;
import az.ingress.business.dto.SpeechTranscriptionResponse;
import az.ingress.business.guardrail.InFlightTranscriptionLimiter;
import az.ingress.business.service.SpeechService;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.exception.SpeechDisabledException;
import az.ingress.core.exception.SpeechFormatNotSupportedException;
import az.ingress.core.exception.SpeechNotRecognizedException;
import az.ingress.core.exception.SpeechTooLargeException;
import az.ingress.core.security.CustomerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * Not transactional: nothing is read from or written to the database. The audio is kept only in memory; neither it nor the
 * recognized text (may contain personal data) is logged.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SpeechServiceImpl implements SpeechService {

    /**
     * Accepted media types (without parameters such as {@code codecs=opus}) and the file extension sent to the STT server.
     */
    private static final Map<String, String> EXTENSIONS = Map.ofEntries(
        Map.entry("audio/webm", "webm"),
        Map.entry("video/webm", "webm"),
        Map.entry("audio/ogg", "ogg"),
        Map.entry("application/ogg", "ogg"),
        Map.entry("audio/wav", "wav"),
        Map.entry("audio/wave", "wav"),
        Map.entry("audio/x-wav", "wav"),
        Map.entry("audio/vnd.wave", "wav"),
        Map.entry("audio/mpeg", "mp3"),
        Map.entry("audio/mp3", "mp3"),
        Map.entry("audio/mp4", "mp4"),
        Map.entry("video/mp4", "mp4"),
        Map.entry("audio/m4a", "m4a"),
        Map.entry("audio/x-m4a", "m4a"));

    private final ChatbotProperties properties;
    private final SpeechToTextClient speechToTextClient;
    private final InFlightTranscriptionLimiter limiter;

    private static String extension(String contentType) {
        try {
            MediaType type = MediaType.parseMediaType(contentType == null ? "" : contentType);
            String extension = EXTENSIONS.get((type.getType() + "/" + type.getSubtype()).toLowerCase());
            if (extension != null) {
                return extension;
            }
        } catch (InvalidMediaTypeException e) {
            // handled below, like an unknown type
        }
        throw new SpeechFormatNotSupportedException();
    }

    private static byte[] readBytes(MultipartFile audio) {
        try {
            return audio.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the uploaded audio", e);
        }
    }

    @Override
    public SpeechTranscriptionResponse transcribe(CustomerContext customer, MultipartFile audio) {
        if (!properties.speech().enabled()) {
            throw new SpeechDisabledException();
        }
        if (audio.isEmpty()) {
            throw new SpeechNotRecognizedException();
        }
        if (audio.getSize() > properties.speech().maxFileSize().toBytes()) {
            throw new SpeechTooLargeException();
        }
        String extension = extension(audio.getContentType());

        try (var permit = limiter.acquire(customer.customerId())) {
            long startedAt = System.nanoTime();
            String text = clean(speechToTextClient.transcribe(readBytes(audio), "audio." + extension));
            log.info("Speech transcribed: fileSize={} bytes, duration={} ms, textLength={}", audio.getSize(),
                (System.nanoTime() - startedAt) / 1_000_000, text.length());
            if (text.isEmpty()) {
                throw new SpeechNotRecognizedException();
            }
            return new SpeechTranscriptionResponse(text);
        }
    }

    private String clean(String text) {
        String cleaned = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        int maxLength = properties.guardrail().maxQuestionLength();
        return cleaned.length() <= maxLength ? cleaned : cleaned.substring(0, maxLength).strip();
    }
}
