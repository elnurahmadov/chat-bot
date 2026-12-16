package az.ingress.core.prompt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Prompt templates from {@code src/main/resources/prompts/}. Never hard-code prompts in Java.
 */
@Component
public class PromptTemplates {

    /**
     * What the model replies (as defined in {@code system-prompt.st}) when the documents do not contain the answer.
     */
    public static final String NO_ANSWER_MARKER = "[[NO_ANSWER]]";

    /**
     * What the model replies (as defined in {@code system-prompt.st}) when the customer asks about the assistant itself;
     * the backend answers with a fixed text instead.
     */
    public static final String ABOUT_ASSISTANT_MARKER = "[[ABOUT_ASSISTANT]]";

    private final Resource systemPrompt;
    private final Resource userPrompt;
    private final Resource classifySystemPrompt;
    private final Resource classifyUserPrompt;

    public PromptTemplates(@Value("classpath:prompts/system-prompt.st") Resource systemPrompt,
                           @Value("classpath:prompts/user-prompt.st") Resource userPrompt,
                           @Value("classpath:prompts/classify-question-system.st") Resource classifySystemPrompt,
                           @Value("classpath:prompts/classify-question-user.st") Resource classifyUserPrompt) {
        this.systemPrompt = systemPrompt;
        this.userPrompt = userPrompt;
        this.classifySystemPrompt = classifySystemPrompt;
        this.classifyUserPrompt = classifyUserPrompt;
    }

    /**
     * Role and grounding rules of the answer, incl. the {@link #NO_ANSWER_MARKER}. No parameters.
     */
    public Resource systemPrompt() {
        return systemPrompt;
    }

    /**
     * Parameters: {@code documents}, {@code question}.
     */
    public Resource userPrompt() {
        return userPrompt;
    }

    /**
     * Classification of a question no document matched: BANK_RELATED, NOT_BANK_RELATED (followed by " | " and a short
     * topic), ABUSIVE, SMALL_TALK or ABOUT_ASSISTANT. No parameters.
     */
    public Resource classifySystemPrompt() {
        return classifySystemPrompt;
    }

    /**
     * Parameters: {@code history}, {@code question}, {@code language} (English name of the language the topic of a
     * NOT_BANK_RELATED message must be written in: the language of the reply template, {@code chat.reply-language}).
     */
    public Resource classifyUserPrompt() {
        return classifyUserPrompt;
    }
}
