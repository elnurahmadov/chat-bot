package az.ingress.business.rag;

import az.ingress.business.service.ChatTurn;
import az.ingress.core.enums.MessageRole;
import az.ingress.core.enums.QuestionCategory;
import az.ingress.core.prompt.PromptTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Short LLM call that decides what happens with a question no document matched. The history is given as delimited
 * data so that follow-up questions are classified in context.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuestionClassifier {

    private static final String NO_HISTORY = "(none)";

    /**
     * Separates the label from the topic in a {@code NOT_BANK_RELATED} reply ({@code classify-question-system.st}).
     */
    private static final String TOPIC_SEPARATOR = "|";

    /**
     * Max length of the topic shown in the refusal.
     */
    static final int MAX_TOPIC_LENGTH = 60;

    /**
     * Characters a topic may keep: letters (with their marks), digits, spaces and a little punctuation. Anything else
     * (quotes, brackets, markup, emojis, line breaks) is removed — the topic is model output shown to the customer.
     */
    private static final Pattern NOT_ALLOWED_IN_TOPIC = Pattern.compile("[^\\p{L}\\p{M}\\p{N} ,.'%/-]");
    private static final Pattern EDGE_PUNCTUATION = Pattern.compile("^[ ,.'%/-]+|[ ,.'%/-]+$");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    private final ChatClient chatClient;
    private final PromptTemplates prompts;

    /**
     * Reads the label from the model output (the part before {@link #TOPIC_SEPARATOR}). Anything unexpected counts as
     * {@link QuestionCategory#BANK_RELATED}, so that a customer's question is rather seen by an operator than refused.
     */
    static QuestionCategory parse(String output) {
        String label = labelPart(output).toUpperCase(Locale.ROOT);
        if (label.contains(QuestionCategory.ABOUT_ASSISTANT.name())) {
            return QuestionCategory.ABOUT_ASSISTANT;
        }
        if (label.contains(QuestionCategory.NOT_BANK_RELATED.name())) {
            return QuestionCategory.NOT_BANK_RELATED;
        }
        if (label.contains(QuestionCategory.ABUSIVE.name())) {
            return QuestionCategory.ABUSIVE;
        }
        if (label.contains(QuestionCategory.GOODBYE.name())) {
            return QuestionCategory.GOODBYE;
        }
        if (label.contains(QuestionCategory.THANKS.name())) {
            return QuestionCategory.THANKS;
        }
        if (label.contains(QuestionCategory.SMALL_TALK.name())) {
            return QuestionCategory.SMALL_TALK;
        }
        return QuestionCategory.BANK_RELATED;
    }

    private static String labelPart(String output) {
        if (output == null) {
            return "";
        }
        int separator = output.indexOf(TOPIC_SEPARATOR);
        return (separator < 0 ? output : output.substring(0, separator)).strip();
    }

    /**
     * The short topic after {@link #TOPIC_SEPARATOR} in the model output, cleaned: first line only, only allowed
     * characters, single spaces, no punctuation at the ends, at most {@link #MAX_TOPIC_LENGTH} characters (cut at a word
     * boundary when possible). {@code null} when there is no usable topic — the caller then shows the general refusal.
     */
    static String topic(String output) {
        if (output == null) {
            return null;
        }
        int separator = output.indexOf(TOPIC_SEPARATOR);
        if (separator < 0) {
            return null;
        }
        String topic = output.substring(separator + 1).strip().lines().findFirst().orElse("");
        topic = clean(NOT_ALLOWED_IN_TOPIC.matcher(topic).replaceAll(" "));
        if (topic.length() > MAX_TOPIC_LENGTH) {
            int lastSpace = topic.lastIndexOf(' ', MAX_TOPIC_LENGTH);
            topic = clean(topic.substring(0, lastSpace > 0 ? lastSpace : MAX_TOPIC_LENGTH));
        }
        if (!LETTER.matcher(topic).find() || containsLabel(topic)) {
            return null;
        }
        return topic;
    }

    private static String clean(String text) {
        return EDGE_PUNCTUATION.matcher(SPACES.matcher(text).replaceAll(" ")).replaceAll("");
    }

    /**
     * The model repeated a label instead of naming the topic.
     */
    private static boolean containsLabel(String topic) {
        String upper = topic.toUpperCase(Locale.ROOT).replace(' ', '_');
        for (QuestionCategory category : QuestionCategory.values()) {
            if (upper.contains(category.name())) {
                return true;
            }
        }
        return false;
    }

    private static String formatHistory(List<ChatTurn.HistoryMessage> history) {
        if (history.isEmpty()) {
            return NO_HISTORY;
        }
        return history.stream()
            .map(m -> (m.role() == MessageRole.USER ? "Customer: " : "Assistant: ") + m.content())
            .collect(Collectors.joining("\n"));
    }

    /**
     * Throws the client's exception when the model is not reachable.
     *
     * @param topicLanguage English name of the language the topic of a {@link QuestionCategory#NOT_BANK_RELATED} message
     *                      is written in: the language of the reply template it is put into (e.g. "Azerbaijani")
     */
    public Classification classify(List<ChatTurn.HistoryMessage> history, String maskedQuestion, String topicLanguage) {
        ChatResponse response = chatClient.prompt()
            .system(prompts.classifySystemPrompt())
            .user(user -> user.text(prompts.classifyUserPrompt())
                .param("history", formatHistory(history))
                .param("question", maskedQuestion)
                .param("language", topicLanguage))
            .call()
            .chatResponse();
        String output = response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
        QuestionCategory category = parse(output);
        String topic = category == QuestionCategory.NOT_BANK_RELATED ? topic(output) : null;
        log.debug("Question classified as {} (model output: {})", category, output);
        if (response == null) {
            return new Classification(category, topic, null, null, null);
        }
        Usage usage = response.getMetadata().getUsage();
        return new Classification(category, topic, response.getMetadata().getModel(), usage.getPromptTokens(),
            usage.getCompletionTokens());
    }

    /**
     * The category, the cleaned topic of a {@link QuestionCategory#NOT_BANK_RELATED} message ({@code null} when none or
     * another category) and the audit data of the classification call.
     */
    public record Classification(QuestionCategory category, String topic, String modelName, Integer promptTokens,
                                 Integer completionTokens) {
    }
}
