package az.ingress.core.prompt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Prompt templates from {@code src/main/resources/prompts/}. Never hard-code prompts in Java.
 */
@Component
public class PromptTemplates {

    private final Resource systemPrompt;
    private final Resource userPrompt;

    public PromptTemplates(@Value("classpath:prompts/system-prompt.st") Resource systemPrompt,
                           @Value("classpath:prompts/user-prompt.st") Resource userPrompt) {
        this.systemPrompt = systemPrompt;
        this.userPrompt = userPrompt;
    }

    /**
     * Role and grounding rules. No parameters.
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
}
