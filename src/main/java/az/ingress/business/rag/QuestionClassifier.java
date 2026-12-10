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

    private final ChatClient chatClient;
    private final PromptTemplates prompts;

    /**
     * Reads the label from the model output. Anything unexpected counts as {@link QuestionCategory#BANK_RELATED}, so that
     * a customer's question is rather seen by an operator than refused.
     */
    static QuestionCategory parse(String output) {
        String label = output == null ? "" : output.strip().toUpperCase(Locale.ROOT);
        if (label.contains(QuestionCategory.ABOUT_ASSISTANT.name())) {
            return QuestionCategory.ABOUT_ASSISTANT;
        }
        if (label.contains(QuestionCategory.NOT_BANK_RELATED.name())) {
            return QuestionCategory.NOT_BANK_RELATED;
        }
        if (label.contains(QuestionCategory.SMALL_TALK.name())) {
            return QuestionCategory.SMALL_TALK;
        }
        return QuestionCategory.BANK_RELATED;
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
     */
    public Classification classify(List<ChatTurn.HistoryMessage> history, String maskedQuestion) {
        ChatResponse response = chatClient.prompt()
            .system(prompts.classifySystemPrompt())
            .user(user -> user.text(prompts.classifyUserPrompt())
                .param("history", formatHistory(history))
                .param("question", maskedQuestion))
            .call()
            .chatResponse();
        String output = response == null || response.getResult() == null ? null : response.getResult().getOutput().getText();
        QuestionCategory category = parse(output);
        log.debug("Question classified as {} (model output: {})", category, output);
        if (response == null) {
            return new Classification(category, null, null, null);
        }
        Usage usage = response.getMetadata().getUsage();
        return new Classification(category, response.getMetadata().getModel(), usage.getPromptTokens(), usage.getCompletionTokens());
    }

    /**
     * The category and the audit data of the classification call.
     */
    public record Classification(QuestionCategory category, String modelName, Integer promptTokens, Integer completionTokens) {
    }
}
