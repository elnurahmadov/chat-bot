package az.ingress.business.service.impl;

import az.ingress.business.dto.ChatAnswerResponse;
import az.ingress.business.dto.ChatQuestionRequest;
import az.ingress.business.guardrail.InFlightQuestionLimiter;
import az.ingress.business.guardrail.PiiMasker;
import az.ingress.business.rag.DocumentRetrievalService;
import az.ingress.business.rag.QuestionClassifier;
import az.ingress.business.service.AnswerRecord;
import az.ingress.business.service.ChatService;
import az.ingress.business.service.ChatTurn;
import az.ingress.business.service.ConversationService;
import az.ingress.core.configuration.ChatbotProperties;
import az.ingress.core.entity.ChatMessage;
import az.ingress.core.entity.ChatMessageSource;
import az.ingress.core.exception.ModelUnavailableException;
import az.ingress.core.exception.QuestionTooLongException;
import az.ingress.core.prompt.PromptTemplates;
import az.ingress.core.security.CustomerContext;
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

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static az.ingress.business.rag.ChunkMetadata.DOCUMENT_ID;
import static az.ingress.business.rag.ChunkMetadata.TITLE;
import static az.ingress.core.enums.MessageRole.ASSISTANT;
import static az.ingress.core.enums.MessageRole.SYSTEM;
import static az.ingress.core.enums.MessageRole.USER;
import static az.ingress.core.prompt.PromptTemplates.ABOUT_ASSISTANT_MARKER;
import static az.ingress.core.prompt.PromptTemplates.NO_ANSWER_MARKER;

/**
 * One question → AI answer, fixed reply or handoff to the operators:
 * length check → in-flight limit → PII masking → store question → (handed off: stop) → retrieve (access-filtered) →
 * no chunks: classify → chunks: LLM (its "no answer" marker hands off) → store reply with source and audit data.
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
    private final QuestionClassifier questionClassifier;
    private final PiiMasker piiMasker;
    private final InFlightQuestionLimiter inFlightLimiter;
    private final ChatbotProperties properties;
    private final MessageSource messageSource;

    private static List<Message> toMessages(List<ChatTurn.HistoryMessage> history) {
        return history.stream()
            .map(m -> m.role() == USER ? (Message) new UserMessage(m.content()) : new AssistantMessage(m.content()))
            .toList();
    }

    /**
     * Numbered chunks with their document title.
     */
    private static String formatDocuments(List<Document> documents) {
        return IntStream.range(0, documents.size())
            .mapToObj(i -> "[%d] Title: %s%n%s".formatted(i + 1, documents.get(i).getMetadata().get(TITLE),
                documents.get(i).getText()))
            .collect(Collectors.joining("\n\n"));
    }

    private static List<ChatMessageSource> toSources(List<Document> documents) {
        return documents.stream()
            .map(d -> new ChatMessageSource(
                UUID.fromString(d.getId()),
                toUuid(d.getMetadata().get(DOCUMENT_ID)),
                (String) d.getMetadata().get(TITLE),
                d.getScore(),
                d.getText()))
            .toList();
    }

    private static UUID toUuid(Object value) {
        return value == null ? null : UUID.fromString(value.toString());
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    @Override
    public ChatAnswerResponse ask(CustomerContext customer, ChatQuestionRequest request) {
        String question = request.question().strip();
        int maxLength = properties.guardrail().maxQuestionLength();
        if (question.length() > maxLength) {
            throw new QuestionTooLongException(maxLength);
        }

        try (InFlightQuestionLimiter.Permit ignored = inFlightLimiter.acquire(customer.customerId())) {
            String maskedQuestion = piiMasker.mask(question);
            ChatTurn turn = conversationService.startTurn(customer, request.conversationId(), maskedQuestion);
            log.debug("Masked question in conversation {}: {}", turn.conversationId(), maskedQuestion);

            if (turn.answeredByOperator()) {
                log.info("Question stored for the operator: conversation={}, status={}", turn.conversationId(), turn.status());
                return new ChatAnswerResponse(turn.conversationId(), turn.status(), null, null, null, null);
            }

            long start = System.nanoTime();
            List<Document> documents = retrieve(maskedQuestion);
            return documents.isEmpty()
                ? replyWithoutDocuments(turn, maskedQuestion, start)
                : replyFromDocuments(turn, maskedQuestion, documents, start);
        }
    }

    private List<Document> retrieve(String question) {
        try {
            return retrievalService.retrieve(question);
        } catch (RuntimeException ex) {
            log.error("Retrieval failed", ex);
            throw new ModelUnavailableException(ex);
        }
    }

    /**
     * Nothing relevant in the knowledge base: the question is classified, only questions about the bank go to the
     * operators.
     */
    private ChatAnswerResponse replyWithoutDocuments(ChatTurn turn, String question, long start) {
        QuestionClassifier.Classification classification;
        try {
            classification = questionClassifier.classify(turn.history(), question);
        } catch (RuntimeException ex) {
            log.error("Question classification failed", ex);
            throw new ModelUnavailableException(ex);
        }
        String fixedReplyKey = switch (classification.category()) {
            case NOT_BANK_RELATED -> "chat.not-bank-related";
            case SMALL_TALK -> "chat.small-talk";
            case ABOUT_ASSISTANT -> "chat.about-assistant";
            case BANK_RELATED -> null;
        };
        AnswerRecord record = new AnswerRecord(fixedReplyKey == null ? message("chat.handed-off") : message(fixedReplyKey),
            classification.modelName(), classification.promptTokens(), classification.completionTokens(), elapsedMs(start), List.of());
        return fixedReplyKey == null ? handOff(turn, record) : saveAnswer(turn, record);
    }

    private ChatAnswerResponse replyFromDocuments(ChatTurn turn, String question, List<Document> documents, long start) {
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
        if (response != null && text != null && text.contains(ABOUT_ASSISTANT_MARKER)) {
            // A question about the assistant itself: the fixed reply, not built from the retrieved documents
            Usage usage = response.getMetadata().getUsage();
            return saveAnswer(turn, new AnswerRecord(message("chat.about-assistant"), response.getMetadata().getModel(),
                usage.getPromptTokens(), usage.getCompletionTokens(), elapsedMs(start), List.of()));
        }
        if (response == null || !StringUtils.hasText(text) || text.contains(NO_ANSWER_MARKER)) {
            Usage usage = response == null ? null : response.getMetadata().getUsage();
            return handOff(turn, new AnswerRecord(message("chat.handed-off"),
                response == null ? null : response.getMetadata().getModel(),
                usage == null ? null : usage.getPromptTokens(),
                usage == null ? null : usage.getCompletionTokens(),
                elapsedMs(start), toSources(documents)));
        }
        // getUsage() is never null: Spring AI returns EmptyUsage (0 tokens) when the model reports none
        Usage usage = response.getMetadata().getUsage();
        return saveAnswer(turn, new AnswerRecord(text.strip(), response.getMetadata().getModel(),
            usage.getPromptTokens(), usage.getCompletionTokens(), elapsedMs(start), toSources(documents)));
    }

    private ChatAnswerResponse saveAnswer(ChatTurn turn, AnswerRecord answer) {
        ChatMessage saved = conversationService.saveAnswer(turn.conversationId(), answer);
        log.info("Chat answer saved: conversation={}, message={}, model={}, promptTokens={}, completionTokens={}, {} ms",
            turn.conversationId(), saved.getId(), answer.modelName(), answer.promptTokens(), answer.completionTokens(),
            answer.latencyMs());
        return new ChatAnswerResponse(turn.conversationId(), saved.getConversation().getStatus(), saved.getId(),
            ASSISTANT, answer.content(), message("chat.disclaimer"));
    }

    /**
     * The AI cannot answer: the conversation goes to the operators. If it was closed while the AI was working, the
     * outcome is still stored as the regular "no information" answer.
     */
    private ChatAnswerResponse handOff(ChatTurn turn, AnswerRecord reply) {
        AnswerRecord notice = reply.unanswered(turn.questionId());
        return conversationService.handOff(turn.conversationId(), notice)
            .map(saved -> new ChatAnswerResponse(turn.conversationId(), saved.getConversation().getStatus(), saved.getId(),
                SYSTEM, notice.content(), null))
            .orElseGet(() -> saveAnswer(turn, new AnswerRecord(message("chat.no-information"), notice.modelName(),
                notice.promptTokens(), notice.completionTokens(), notice.latencyMs(), notice.sources(), notice.unansweredQuestionId())));
    }

    private String message(String key) {
        return messageSource.getMessage(key, null, key, LocaleContextHolder.getLocale());
    }
}
