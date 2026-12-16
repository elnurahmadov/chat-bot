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
import az.ingress.core.enums.CloseReason;
import az.ingress.core.enums.QuestionCategory;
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
 * length check → in-flight limit → PII masking → store question → (handed off: stop) → retrieve with the question →
 * no chunks: classify (bank question: retrieve again with the previous question too) → chunks: LLM (its "no answer"
 * marker hands off) → store reply with source and audit data.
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

    /**
     * Text of the vector search: the customer's last question in the history (already masked) + a space + the new
     * question, so that a short follow-up ("bəs məbləğ?") finds the chunks of the topic asked before. Only the new
     * question when disabled or when the history has no customer question.
     */
    static String searchQuery(boolean includePreviousQuestion, List<ChatTurn.HistoryMessage> history, String question) {
        if (!includePreviousQuestion) {
            return question;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatTurn.HistoryMessage message = history.get(i);
            if (message.role() == USER && StringUtils.hasText(message.content())) {
                return message.content().strip() + " " + question;
            }
        }
        return question;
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
                return new ChatAnswerResponse(turn.conversationId(), turn.status(), null, null, null, null, false);
            }

            long start = System.nanoTime();
            List<Document> documents = retrieve(maskedQuestion);
            return documents.isEmpty()
                ? replyWithoutDocuments(customer, turn, maskedQuestion, start)
                : replyFromDocuments(turn, maskedQuestion, documents, null, start);
        }
    }

    /**
     * Second search for a {@link QuestionCategory#BANK_RELATED} question the new question alone found nothing for: the
     * previous customer question + the new one, so that a short follow-up ("bəs məbləğ?") finds the chunks of the topic
     * asked before. Empty when disabled or there is no previous customer question. The combined text is used for the
     * search only: the model and the stored question get the new question alone.
     */
    private List<Document> retrieveWithPreviousQuestion(List<ChatTurn.HistoryMessage> history, String question) {
        String combined = searchQuery(properties.rag().includePreviousQuestion(), history, question);
        if (combined.equals(question)) {
            return List.of();
        }
        log.debug("Bank question without chunks, searching again with the previous question");
        return retrieve(combined);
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
     * Nothing relevant in the knowledge base for the question alone: the question is classified. Fixed reply for
     * everything but a question about the bank; such a question is searched again together with the previous customer
     * question (a follow-up), and goes to the operators when that finds nothing either or the model has no answer.
     */
    private ChatAnswerResponse replyWithoutDocuments(CustomerContext customer, ChatTurn turn, String question, long start) {
        QuestionClassifier.Classification classification;
        try {
            classification = questionClassifier.classify(turn.history(), question, message("chat.reply-language"));
        } catch (RuntimeException ex) {
            log.error("Question classification failed", ex);
            throw new ModelUnavailableException(ex);
        }
        if (classification.category() == QuestionCategory.BANK_RELATED) {
            List<Document> documents = retrieveWithPreviousQuestion(turn.history(), question);
            if (!documents.isEmpty()) {
                return replyFromDocuments(turn, question, documents, classification, start);
            }
        }
        String fixedReply = switch (classification.category()) {
            // The topic is already cleaned by the classifier; without one the general refusal is used
            case NOT_BANK_RELATED -> classification.topic() == null
                ? message("chat.not-bank-related")
                : message("chat.not-bank-related-topic", classification.topic());
            case ABUSIVE -> message("chat.abusive");
            case GOODBYE -> message("chat.goodbye");
            case THANKS -> message("chat.thanks");
            case SMALL_TALK -> message("chat.small-talk");
            case ABOUT_ASSISTANT -> message("chat.about-assistant");
            case BANK_RELATED -> null;
        };
        AnswerRecord record = new AnswerRecord(fixedReply == null ? message("chat.handed-off") : fixedReply,
            classification.modelName(), classification.promptTokens(), classification.completionTokens(), elapsedMs(start), List.of());
        if (fixedReply == null) {
            return handOff(turn, record);
        }
        return classification.category() == QuestionCategory.GOODBYE ? endByCustomer(customer, turn, record) : saveAnswer(turn, record);
    }

    /**
     * The customer said goodbye: the reply is stored and the conversation closed ({@code CUSTOMER_ENDED}); the UI then
     * offers the star rating. No rating is requested when the conversation could not be closed (e.g. it expired meanwhile).
     */
    private ChatAnswerResponse endByCustomer(CustomerContext customer, ChatTurn turn, AnswerRecord answer) {
        ChatMessage saved = conversationService.saveAnswerAndEnd(turn.conversationId(), customer.customerId(), answer);
        log.info("Conversation {} ended by the customer, message={}", turn.conversationId(), saved.getId());
        return answerResponse(turn, saved, answer, saved.getConversation().getCloseReason() == CloseReason.CUSTOMER_ENDED);
    }

    /**
     * @param classification the classification made before a follow-up search ({@code null} when the question alone found
     *                       chunks); its tokens are added to the audit data of the answer
     */
    private ChatAnswerResponse replyFromDocuments(ChatTurn turn, String question, List<Document> documents,
                                                  QuestionClassifier.Classification classification, long start) {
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
        // getUsage() is never null: Spring AI returns EmptyUsage (0 tokens) when the model reports none
        Usage usage = response == null ? null : response.getMetadata().getUsage();
        String model = response == null ? null : response.getMetadata().getModel();
        Integer promptTokens = plus(usage == null ? null : usage.getPromptTokens(),
            classification == null ? null : classification.promptTokens());
        Integer completionTokens = plus(usage == null ? null : usage.getCompletionTokens(),
            classification == null ? null : classification.completionTokens());
        if (text != null && text.contains(ABOUT_ASSISTANT_MARKER)) {
            // A question about the assistant itself: the fixed reply, not built from the retrieved documents
            return saveAnswer(turn, new AnswerRecord(message("chat.about-assistant"), model, promptTokens, completionTokens,
                elapsedMs(start), List.of()));
        }
        if (!StringUtils.hasText(text) || text.contains(NO_ANSWER_MARKER)) {
            return handOff(turn, new AnswerRecord(message("chat.handed-off"), model, promptTokens, completionTokens,
                elapsedMs(start), toSources(documents)));
        }
        return saveAnswer(turn, new AnswerRecord(text.strip(), model, promptTokens, completionTokens, elapsedMs(start),
            toSources(documents)));
    }

    /**
     * Sum of the token counts of two model calls; {@code null} only when neither reported one.
     */
    private static Integer plus(Integer a, Integer b) {
        if (a == null) {
            return b;
        }
        return b == null ? a : a + b;
    }

    private ChatAnswerResponse saveAnswer(ChatTurn turn, AnswerRecord answer) {
        ChatMessage saved = conversationService.saveAnswer(turn.conversationId(), answer);
        log.info("Chat answer saved: conversation={}, message={}, model={}, promptTokens={}, completionTokens={}, {} ms",
            turn.conversationId(), saved.getId(), answer.modelName(), answer.promptTokens(), answer.completionTokens(),
            answer.latencyMs());
        return answerResponse(turn, saved, answer, false);
    }

    private ChatAnswerResponse answerResponse(ChatTurn turn, ChatMessage saved, AnswerRecord answer, boolean ratingRequested) {
        return new ChatAnswerResponse(turn.conversationId(), saved.getConversation().getStatus(), saved.getId(),
            ASSISTANT, answer.content(), message("chat.disclaimer"), ratingRequested);
    }

    /**
     * The AI cannot answer: the conversation goes to the operators. If it was closed while the AI was working, the
     * outcome is still stored as the regular "no information" answer.
     */
    private ChatAnswerResponse handOff(ChatTurn turn, AnswerRecord reply) {
        AnswerRecord notice = reply.unanswered(turn.questionId());
        return conversationService.handOff(turn.conversationId(), notice)
            .map(saved -> new ChatAnswerResponse(turn.conversationId(), saved.getConversation().getStatus(), saved.getId(),
                SYSTEM, notice.content(), null, false))
            .orElseGet(() -> saveAnswer(turn, new AnswerRecord(message("chat.no-information"), notice.modelName(),
                notice.promptTokens(), notice.completionTokens(), notice.latencyMs(), notice.sources(), notice.unansweredQuestionId())));
    }

    private String message(String key, Object... args) {
        return messageSource.getMessage(key, args, key, LocaleContextHolder.getLocale());
    }
}
