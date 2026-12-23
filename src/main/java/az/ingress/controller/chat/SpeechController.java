package az.ingress.controller.chat;

import az.ingress.business.dto.SpeechTranscriptionResponse;
import az.ingress.business.service.SpeechService;
import az.ingress.core.security.CustomerContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

@RestController
@RequestMapping("/api/v1/speech")
@RequiredArgsConstructor
@Tag(name = "Speech", description = "Voice input: a customer's recording is turned into text")
public class SpeechController {

    private final SpeechService speechService;

    @PostMapping(path = "/transcribe", consumes = MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Turn a recording into text",
        description = "Returns the recognized text (max 500 characters) for the customer to check; it does NOT send a question "
            + "and stores nothing. Formats: webm, ogg, wav, mp3, mp4 / m4a. Errors: 404 voice input is switched off, "
            + "413 file too large, 415 other format, 422 empty file or no speech recognized, 429 the customer's previous "
            + "recording is still being processed, 503 the speech-to-text server is unavailable or timed out.")
    public SpeechTranscriptionResponse transcribe(@Parameter(hidden = true) CustomerContext customer,
                                                  @RequestPart("audio") MultipartFile audio) {
        return speechService.transcribe(customer, audio);
    }
}
