package az.ingress.business.service.impl;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.business.dto.SourceResponse;
import az.ingress.business.guardrail.InFlightQuestionLimiter;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.rag.ChunkMetadata;
import az.ingress.business.rag.DocumentRetrievalService;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatService;
import az.ingress.business.service.ChatTurn;
import az.ingress.business.service.ConversationService;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.ChatMessageSource;
import az.ingress.core.entity.MessageRole;
import az.ingress.core.exception.ModelUnavailableException;
import az.ingress.core.exception.QuestionTooLongException;
import az.ingress.core.prompt.PromptTemplates;
import az.ingress.core.security.EmployeeContext;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.document.Document;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * One question → one grounded answer:
 * length check → in-flight limit → PII masking → store question → retrieve (access-filtered) →
 * LLM (only if relevant chunks were found) → store answer with source and audit data.
 * Deliberately not transactional: the LLM call can take minutes and must not hold a DB connection.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private final ChatClient chatClient;
    private final PromptTemplates prompts;
    private final ConversationService conversationService;
    private final DocumentRetrievalService retrievalService;
    private final PiiMasker piiMasker;
    private final InFlightQuestionLimiter inFlightLimiter;
    private final ChatbotProperties properties;
    private final MessageSource messageSource;

    @Override
    public ChatAnswerResponse ask(EmployeeContext employee, ChatQuestionRequest request) {
        String question = request.question().strip();
        int maxLength = properties.guardrail().maxQuestionLength();
        if (question.length() > maxLength) {
            throw new QuestionTooLongException(maxLength);
        }

        try (InFlightQuestionLimiter.Permit ignored = inFlightLimiter.acquire(employee.username())) {
            String maskedQuestion = piiMasker.mask(question);
            ChatTurn turn = conversationService.startTurn(employee, request.conversationId(), maskedQuestion);
            log.debug("Masked question in conversation {}: {}", turn.conversationId(), maskedQuestion);

            long start = System.nanoTime();
            List<Document> documents = retrieve(employee, maskedQuestion);
            AnswerRecord answer = documents.isEmpty()
                    ? noInformationAnswer(start)
                    : generateAnswer(turn, maskedQuestion, documents, start);

            ChatMessage saved = conversationService.saveAnswer(turn.conversationId(), answer);
            log.info("Chat answer saved: conversation={}, message={}, model={}, promptTokens={}, completionTokens={}, {} ms",
                    turn.conversationId(), saved.getId(), answer.modelName(), answer.promptTokens(), answer.completionTokens(),
                    answer.latencyMs());
            return new ChatAnswerResponse(turn.conversationId(), saved.getId(), answer.content(),
                    SourceResponse.distinctByDocument(answer.sources()), message("chat.disclaimer"));
        }
    }

    private List<Document> retrieve(EmployeeContext employee, String question) {
        try {
            return retrievalService.retrieve(employee, question);
        } catch (RuntimeException ex) {
            log.error("Retrieval failed", ex);
            throw new ModelUnavailableException(ex);
        }
    }

    /** Nothing relevant (or nothing the employee may read): fixed answer, no LLM call, no hallucination risk. */
    private AnswerRecord noInformationAnswer(long start) {
        return new AnswerRecord(message("chat.no-information"), null, null, null, elapsedMs(start), List.of());
    }

    private AnswerRecord generateAnswer(ChatTurn turn, String question, List<Document> documents, long start) {
        log.info("Calling LLM: conversation={}, chunks={}, history={} (can take minutes on CPU-only model servers)",
                turn.conversationId(), documents.size(), turn.history().size());
        ChatResponse response;
        try {
            response = chatClient.prompt()
                    .messages(toMessages(turn.history()))
                    .user(user -> user.text(prompts.userPrompt())
                            .param("documents", formatDocuments(documents))
                            .param("question", question))
                    .call()
                    .chatResponse();
        } catch (RuntimeException ex) {
            log.error("LLM call failed", ex);
            throw new ModelUnavailableException(ex);
        }

        String text = response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
        if (!StringUtils.hasText(text)) {
            return noInformationAnswer(start);
        }
        Usage usage = response.getMetadata().getUsage();
        return new AnswerRecord(text.strip(), response.getMetadata().getModel(),
                usage == null ? null : usage.getPromptTokens(),
                usage == null ? null : usage.getCompletionTokens(),
                elapsedMs(start), toSources(documents));
    }

    private static List<Message> toMessages(List<ChatTurn.HistoryMessage> history) {
        return history.stream()
                .map(m -> m.role() == MessageRole.USER ? (Message) new UserMessage(m.content()) : new AssistantMessage(m.content()))
                .toList();
    }

    /** Numbered chunks with their document title, so the model can cite the source. */
    private static String formatDocuments(List<Document> documents) {
        return IntStream.range(0, documents.size())
                .mapToObj(i -> "[%d] Title: %s%n%s".formatted(i + 1, documents.get(i).getMetadata().get(ChunkMetadata.TITLE),
                        documents.get(i).getText()))
                .collect(Collectors.joining("\n\n"));
    }

    private static List<ChatMessageSource> toSources(List<Document> documents) {
        return documents.stream()
                .map(d -> new ChatMessageSource(
                        UUID.fromString(d.getId()),
                        toUuid(d.getMetadata().get(ChunkMetadata.DOCUMENT_ID)),
                        (String) d.getMetadata().get(ChunkMetadata.TITLE),
                        d.getScore()))
                .toList();
    }

    private static UUID toUuid(Object value) {
        return value == null ? null : UUID.fromString(value.toString());
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, key, LocaleContextHolder.getLocale());
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
